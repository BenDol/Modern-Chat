package com.modernchat.service;

import com.modernchat.common.ChatMessageBuilder;
import com.modernchat.common.NotificationService;
import com.modernchat.util.FilepathUtil;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Filepath;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.Color;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.regex.Pattern;

import static com.modernchat.ModernChatConfigBase.GROUP;

/**
 * Service for managing user-defined spam/ham corpus for chat filtering.
 * Allows users to mark messages as spam or ham (not spam) to build
 * a personal filter list.
 *
 * Uses the same corpus file names and format as the Spam Filter plugin so
 * its lists can be imported with {@link #importCorpus(Filepath)}.
 */
@Slf4j
@Singleton
public class SpamFilterService implements ChatService
{
    /** Sub-folder of the plugin directory holding the corpus files. */
    public static final String SPAMFILTER_DIR = "spam-filter";
    // Same file names as the Spam Filter plugin so its folder can be imported as-is
    private static final String SPAM_CORPUS_FILE = "user_bad_corpus.txt";
    private static final String HAM_CORPUS_FILE = "user_good_corpus.txt";
    // Plain state key (not a ModernChatConfigBase.Field) so profiles never export it
    private static final String IMPORT_NOTICE_SHOWN_KEY = "spamFilterImportNoticeShown";
    private static final String BYTE_ORDER_MARK = "\uFEFF";
    // Runs on every incoming message, for both the spam and the ham list
    private static final Pattern SCORE_SUFFIX = Pattern.compile("\\s*\\([0-9.]+\\)$");

    @Inject private ConfigManager configManager;
    @Inject private NotificationService notificationService;
    @Inject private ScheduledExecutorService executor;

    // Serialises corpus writes without blocking the client thread on list updates
    private final Object saveLock = new Object();

    /** Set by the plugin from its plugin directory before startUp. */
    private volatile Filepath dataDir;
    private volatile Filepath spamCorpusFile;
    private volatile Filepath hamCorpusFile;

    // Read from the client thread, modified from the client thread and the EDT (import)
    private final Corpus spam = new Corpus();
    private final Corpus ham = new Corpus();

    /** Entries in insertion order, with the constant-time lookup every chat message needs. */
    private static final class Corpus
    {
        private final List<String> entries = new CopyOnWriteArrayList<>();
        private final Set<String> index = ConcurrentHashMap.newKeySet();
        // Bumped for every snapshot taken to save (under the service lock) and the newest
        // one written (under saveLock), so an older snapshot never overwrites a newer file
        private long version;
        private long writtenVersion;

        boolean contains(String entry) {
            return index.contains(entry);
        }

        boolean add(String entry) {
            if (!index.add(entry))
                return false;
            entries.add(entry);
            return true;
        }

        boolean remove(String entry) {
            if (!index.remove(entry))
                return false;
            entries.remove(entry);
            return true;
        }

        void clear() {
            index.clear();
            entries.clear();
        }

        /** Adds in one list copy, however long the import is. Returns how many were new. */
        int addAll(List<String> added) {
            List<String> fresh = new ArrayList<>(added.size());
            for (String entry : added) {
                if (index.add(entry))
                    fresh.add(entry);
            }
            entries.addAll(fresh);
            return fresh.size();
        }
    }

    /**
     * Outcome of {@link #importCorpus(Filepath)}. The found flags say whether each
     * source file existed; the added counts exclude entries we already had.
     */
    @Value
    public static class ImportResult
    {
        boolean foundSpamFile;
        boolean foundHamFile;
        int spamAdded;
        int hamAdded;
    }

    public void setDataDir(Filepath dataDir) {
        this.dataDir = dataDir;
    }

    /**
     * Tell an upgrading player, once, that spam they marked before now has to be
     * imported. Older versions shared .runelite/spam-filter, which Filepath no
     * longer lets us read on our own.
     */
    public void showImportNoticeOnce() {
        if (Boolean.TRUE.equals(configManager.getConfiguration(GROUP, IMPORT_NOTICE_SHOWN_KEY, Boolean.class)))
            return;
        markImportNoticeShown();

        // nothing to tell if we can't save, or the player already has a list here
        if (spamCorpusFile == null || !spam.entries.isEmpty() || !ham.entries.isEmpty())
            return;

        notificationService.pushChatMessage(new ChatMessageBuilder()
            .append("Spam you marked in older versions is no longer loaded automatically. To bring it back, open the ")
            .append(Color.ORANGE, "Modern Chat side panel")
            .append(", click ")
            .append(Color.ORANGE, "Import Spam List")
            .append(" and pick the ")
            .append(Color.ORANGE, SPAMFILTER_DIR)
            .append(" folder inside your .runelite folder."));
    }

    /** Fresh installs have no old list, so the intro marks the notice as seen. */
    public void markImportNoticeShown() {
        configManager.setConfiguration(GROUP, IMPORT_NOTICE_SHOWN_KEY, true);
    }

    @Override
    public void startUp() {
        spam.clear();
        ham.clear();

        Filepath dir = dataDir;
        if (dir == null) {
            log.warn("Spam filter data folder is unavailable, marked messages will not be saved");
            return;
        }

        try {
            spamCorpusFile = dir.joinSegment(SPAM_CORPUS_FILE);
            hamCorpusFile = dir.joinSegment(HAM_CORPUS_FILE);
            ensureDir(dir);
            spam.addAll(readCorpus(spamCorpusFile));
            ham.addAll(readCorpus(hamCorpusFile));
            log.debug("SpamFilterService started - loaded {} spam entries, {} ham entries",
                spam.entries.size(), ham.entries.size());
        } catch (IOException | IllegalArgumentException e) {
            // Saving now would replace the player's lists with whatever got loaded
            spamCorpusFile = null;
            hamCorpusFile = null;
            log.error("Failed to initialize spam filter service, marked messages will not be saved", e);
        }
    }

    @Override
    public void shutDown() {
        // Corpus is saved on each modification, no action needed here
    }

    /**
     * Mark a message as spam. Adds it to the spam corpus.
     *
     * @param message the message text to mark as spam
     */
    public void markSpam(String message) {
        if (message == null || message.isEmpty()) {
            return;
        }

        String cleanMessage = cleanMessage(message);
        appendToCorpus(cleanMessage, spam, spamCorpusFile);
        log.debug("Marked as spam: {}", cleanMessage);
    }

    /**
     * Mark a message as ham (not spam). Adds it to the ham corpus.
     *
     * @param message the message text to mark as ham
     */
    public void markHam(String message) {
        if (message == null || message.isEmpty()) {
            return;
        }

        String cleanMessage = cleanMessage(message);
        appendToCorpus(cleanMessage, ham, hamCorpusFile);
        log.debug("Marked as ham: {}", cleanMessage);
    }

    /**
     * Check if a message is in the spam corpus.
     *
     * @param message the message to check
     * @return true if the message is marked as spam
     */
    public boolean isMarkedSpam(String message) {
        if (message == null || message.isEmpty()) {
            return false;
        }
        String cleanMessage = cleanMessage(message);
        return spam.contains(cleanMessage);
    }

    /**
     * Check if a message is in the ham corpus.
     *
     * @param message the message to check
     * @return true if the message is marked as ham
     */
    public boolean isMarkedHam(String message) {
        if (message == null || message.isEmpty()) {
            return false;
        }
        String cleanMessage = cleanMessage(message);
        return ham.contains(cleanMessage);
    }

    /**
     * Remove a message from the spam corpus.
     *
     * @param message the message to remove
     * @return true if the message was removed
     */
    public synchronized boolean removeFromSpam(String message) {
        if (message == null || message.isEmpty()) {
            return false;
        }
        String cleanMessage = cleanMessage(message);
        boolean removed = spam.remove(cleanMessage);
        if (removed) {
            saveCorpusLater(spamCorpusFile, spam);
            log.debug("Removed from spam corpus: {}", cleanMessage);
        }
        return removed;
    }

    /**
     * Remove a message from the ham corpus.
     *
     * @param message the message to remove
     * @return true if the message was removed
     */
    public synchronized boolean removeFromHam(String message) {
        if (message == null || message.isEmpty()) {
            return false;
        }
        String cleanMessage = cleanMessage(message);
        boolean removed = ham.remove(cleanMessage);
        if (removed) {
            saveCorpusLater(hamCorpusFile, ham);
            log.debug("Removed from ham corpus: {}", cleanMessage);
        }
        return removed;
    }

    /**
     * Get an unmodifiable view of the spam corpus.
     *
     * @return unmodifiable list of spam messages
     */
    public List<String> getSpamCorpusView() {
        return Collections.unmodifiableList(spam.entries);
    }

    /**
     * Get an unmodifiable view of the ham corpus.
     *
     * @return unmodifiable list of ham messages
     */
    public List<String> getHamCorpusView() {
        return Collections.unmodifiableList(ham.entries);
    }

    public List<String> getSpamCorpus() {
        return Collections.unmodifiableList(spam.entries);
    }

    public List<String> getHamCorpus() {
        return Collections.unmodifiableList(ham.entries);
    }

    /**
     * Clear all entries from the spam corpus.
     */
    public synchronized void clearSpamCorpus() {
        spam.clear();
        saveCorpusLater(spamCorpusFile, spam);
        log.debug("Cleared spam corpus");
    }

    /**
     * Clear all entries from the ham corpus.
     */
    public synchronized void clearHamCorpus() {
        ham.clear();
        saveCorpusLater(hamCorpusFile, ham);
        log.debug("Cleared ham corpus");
    }

    /**
     * Merge spam/ham lists from a folder the user picked (e.g. the Spam Filter
     * plugin's .runelite/spam-filter folder). Entries already present are skipped.
     *
     * @param sourceDir folder chosen through {@link Filepath.Chooser}
     */
    public ImportResult importCorpus(Filepath sourceDir) throws IOException {
        if (spamCorpusFile == null || hamCorpusFile == null) {
            // without a data folder the import would only live until restart
            throw new IOException("Modern Chat data folder is unavailable");
        }

        Filepath spamSource = sourceDir.joinSegment(SPAM_CORPUS_FILE);
        Filepath hamSource = sourceDir.joinSegment(HAM_CORPUS_FILE);
        boolean foundSpam = spamSource.isFile();
        boolean foundHam = hamSource.isFile();

        // read outside the lock so marking messages on the client thread never waits on
        // this disk read, and read both first so a failed read imports nothing
        List<String> spamEntries = foundSpam ? readCorpus(spamSource) : Collections.emptyList();
        List<String> hamEntries = foundHam ? readCorpus(hamSource) : Collections.emptyList();

        int spamAdded;
        int hamAdded;
        List<String> spamSnapshot = null;
        List<String> hamSnapshot = null;
        long spamVersion = 0;
        long hamVersion = 0;
        synchronized (this) {
            spamAdded = spam.addAll(spamEntries);
            hamAdded = ham.addAll(hamEntries);
            // Snapshots are taken under the lock so they are ordered against queued saves
            if (spamAdded > 0) {
                spamSnapshot = new ArrayList<>(spam.entries);
                spamVersion = ++spam.version;
            }
            if (hamAdded > 0) {
                hamSnapshot = new ArrayList<>(ham.entries);
                hamVersion = ++ham.version;
            }
        }

        // written outside the lock for the same reason, and before returning so a failed
        // save reaches the player instead of a result the disk does not match
        if (spamSnapshot != null) {
            writeCorpus(spamCorpusFile, spam, spamSnapshot, spamVersion);
        }
        if (hamSnapshot != null) {
            writeCorpus(hamCorpusFile, ham, hamSnapshot, hamVersion);
        }

        log.debug("Imported {} spam and {} ham entries from {}", spamAdded, hamAdded, sourceDir);
        return new ImportResult(foundSpam, foundHam, spamAdded, hamAdded);
    }

    /**
     * Clean a message by removing any score suffix patterns like " (0.85)".
     */
    private String cleanMessage(String message) {
        // Remove spam score suffix if present (e.g., " (0.85)" at the end)
        return SCORE_SUFFIX.matcher(message).replaceAll("").trim();
    }

    private synchronized void appendToCorpus(String message, Corpus corpus, Filepath corpusFile) {
        if (corpus.add(message))
            saveCorpusLater(corpusFile, corpus);
    }

    private static List<String> readCorpus(Filepath file) throws IOException {
        Set<String> entries = new LinkedHashSet<>();
        if (!file.exists()) {
            return new ArrayList<>();
        }

        try (BufferedReader br = file.openBufferedReader()) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                // Editors on Windows may save a byte order mark, which trim() keeps
                if (first && line.startsWith(BYTE_ORDER_MARK))
                    line = line.substring(BYTE_ORDER_MARK.length());
                first = false;

                String trimmed = line.trim();
                if (!trimmed.isEmpty()) {
                    entries.add(trimmed);
                }
            }
        }
        return new ArrayList<>(entries);
    }

    /**
     * Marking runs from menu clicks on the client thread, which must never touch the disk.
     * Callers hold the service lock, which orders the snapshot versions.
     */
    private void saveCorpusLater(Filepath file, Corpus corpus) {
        // Copied now: a plugin restart clears the live list before this save runs
        final List<String> snapshot = new ArrayList<>(corpus.entries);
        final long version = ++corpus.version;
        executor.execute(() -> {
            try {
                writeCorpus(file, corpus, snapshot, version);
            } catch (IOException e) {
                log.error("Failed to save corpus file: {}", file, e);
            }
        });
    }

    private void writeCorpus(Filepath file, Corpus corpus, List<String> entries, long version) throws IOException {
        if (file == null) {
            return; // data folder unavailable, keep the in-memory list only
        }

        StringBuilder sb = new StringBuilder();
        for (String line : entries) {
            sb.append(line).append('\n');
        }

        synchronized (saveLock) {
            // A newer snapshot already reached the disk; writing this one would undo it
            if (version <= corpus.writtenVersion)
                return;
            ensureDir(file.getParent());
            FilepathUtil.writeAtomic(file, sb.toString());
            corpus.writtenVersion = version;
        }
    }

    private static void ensureDir(Filepath dir) throws IOException {
        if (!dir.exists()) {
            dir.createDirectories();
        }
        if (!dir.isDirectory()) {
            throw new IOException("Not a directory: " + dir);
        }
    }
}
