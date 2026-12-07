package com.modernchat;

import com.modernchat.service.ProfileService;
import com.modernchat.service.SpamFilterService;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.Filepath;

import javax.annotation.Nullable;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Locale;

public class ModernChatPanel extends PluginPanel
{
    private final ProfileService profileService;
    private final SpamFilterService spamFilterService;
    private final ConfigManager configManager;

    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JList<String> list = new JList<>(model);

    private final JLabel activeLabel = new JLabel("Active: (none)");
    private final JButton selectBtn = new JButton("Select");
    private final JButton reloadBtn = new JButton("Reload");
    private final JButton copyPathBtn = new JButton("Copy Path");
    private final JButton saveBtn = new JButton("Save");
    private final JButton saveAsBtn = new JButton("Save As");
    private final JButton importSpamBtn = new JButton("Import Spam List");
    private final JLabel builtInHint = new JLabel("<html>Built-in designs can't be changed.<br>"
        + "Select one, then use Save As<br>to make your own copy.</html>");

    public ModernChatPanel(ProfileService profileService, SpamFilterService spamFilterService,
                           ConfigManager configManager) {
        super(false); // no wrap
        this.profileService = profileService;
        this.spamFilterService = spamFilterService;
        this.configManager = configManager;

        setLayout(new BorderLayout(0, 8));
        setBorder(new EmptyBorder(8, 8, 8, 8));

        JLabel title = new JLabel("Modern Chat Profiles");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));

        JPanel top = new JPanel(new BorderLayout());
        top.add(title, BorderLayout.NORTH);
        top.add(activeLabel, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setVisibleRowCount(10);
        list.setCellRenderer(new ProfileRenderer());
        list.addListSelectionListener(e -> updateSaveState());
        list.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    setActiveFromSelection();
                }
            }
        });

        add(new JScrollPane(list), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(3, 1, 0, 3));
        buttons.add(selectBtn);

        builtInHint.setFont(FontManager.getRunescapeSmallFont());
        builtInHint.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.add(builtInHint, BorderLayout.NORTH);
        bottom.add(buttons, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        JPanel inner = new JPanel(new GridLayout(2, 2, 3, 3));
        inner.add(saveBtn);
        inner.add(saveAsBtn);
        inner.add(reloadBtn);
        inner.add(copyPathBtn);
        buttons.add(inner, BorderLayout.SOUTH);
        buttons.add(importSpamBtn);

        importSpamBtn.setToolTipText("Import marked spam from the Spam Filter plugin's spam-filter folder");
        importSpamBtn.addActionListener(ae -> importSpamList());
        selectBtn.addActionListener(ae -> setActiveFromSelection());
        reloadBtn.addActionListener(ae -> loadProfilesIntoList());
        copyPathBtn.setToolTipText("Copy the profiles folder path to your clipboard");
        copyPathBtn.addActionListener(ae -> copyProfilesFolderPath());
        saveBtn.addActionListener(ae -> saveCurrentSettingsToProfile());
        saveAsBtn.addActionListener(ae -> saveCurrentSettingsAsNewProfile());

        // initial load
        loadProfilesIntoList();
        updateActiveLabel();
    }

    /**
     * Called by plugin on shutdown to perform any cleanup if needed.
     */
    public void onClose() {
    }

    private void loadProfilesIntoList() {
        model.clear();
        try {
            profileService.loadAllProfiles();
            listProfiles();
        } catch (Exception ex) {
            listProfiles(); // the built-in designs don't need the profiles folder
            JOptionPane.showMessageDialog(this,
                "Failed to load profiles:\n" + ex.getMessage(),
                "Modern Chat", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void listProfiles() {
        for (String name : profileService.getProfiles().keySet()) {
            model.addElement(name);
        }
        updateActiveLabel();
    }

    private void setActiveFromSelection() {
        String sel = list.getSelectedValue();
        if (sel == null) {
            JOptionPane.showMessageDialog(this,
                "Select a profile first.", "Modern Chat", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        if (!profileService.setActiveProfile(sel)) {
            JOptionPane.showMessageDialog(this,
                "Could not set profile: " + sel, "Modern Chat", JOptionPane.ERROR_MESSAGE);
            return;
        }

        // Apply to RuneLite config
        profileService.applyActiveProfileToConfig();
        updateActiveLabel();

        // TODO: not sure how to reload the config UI properly, warn user to restart
        JOptionPane.showMessageDialog(this,
            "Active profile set to: " + sel + " \n\nPlease restart the client to see the configurations updated.", "Modern Chat", JOptionPane.WARNING_MESSAGE);
    }

    private void updateActiveLabel() {
        String active = profileService.getActiveProfileName().orElse("(none)");
        activeLabel.setText("Active: " + active);
        list.setSelectedValue(active, true);
        updateSaveState();
    }

    /** The profile Save writes to: the selected one, or the active one when none is selected. */
    private @Nullable String saveTarget() {
        String selected = list.getSelectedValue();
        return selected != null ? selected : profileService.getActiveProfileName().orElse(null);
    }

    /** Save would overwrite a built-in design, so it is off for those and the hint points to Save As. */
    private void updateSaveState() {
        boolean builtIn = ProfileService.isBuiltIn(saveTarget());
        saveBtn.setEnabled(!builtIn);
        builtInHint.setVisible(builtIn);
    }

    private void copyProfilesFolderPath() {
        Filepath dir;
        try {
            dir = profileService.getProfilesDir();
            if (dir == null)
                throw new IllegalStateException("Modern Chat data folder is unavailable");
            if (!dir.exists())
                dir.createDirectories();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                "Unable to access the profiles folder:\n" + ex.getMessage(),
                "Modern Chat", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String path = dir.toString();
        String message;
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(path), null);
            message = "Profiles folder path (copied to clipboard):\n" + path;
        } catch (Exception ex) {
            // clipboard can be unavailable or locked by another process
            message = "Profiles folder path:\n" + path;
        }
        JOptionPane.showMessageDialog(this, message,
            "Modern Chat", JOptionPane.INFORMATION_MESSAGE);
    }

    private void saveCurrentSettingsToProfile() {
        // Choose default name: selection -> active -> prompt
        String name = saveTarget();
        if (name == null) {
            name = JOptionPane.showInputDialog(this,
                "Enter a profile name to save current settings:",
                "Save Profile", JOptionPane.PLAIN_MESSAGE);
            if (name == null || name.trim().isEmpty()) return; // cancelled
            name = name.trim();
        }
        if (rejectBuiltInName(name)) return;

        // Confirm overwrite
        int res = JOptionPane.showConfirmDialog(this,
            "Save current Modern Chat settings to profile \"" + name + "\"?\n"
                + "This will overwrite " + name + ".json in your profiles folder.",
            "Confirm Save", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);

        if (res != JOptionPane.OK_OPTION) return;

        try {
            profileService.saveCurrentToProfile(configManager, name);
            // Refresh list & selection
            loadProfilesIntoList();
            list.setSelectedValue(name, true);
            JOptionPane.showMessageDialog(this,
                "Saved to profile: " + name, "Modern Chat", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                "Failed to save profile:\n" + ex.getMessage(),
                "Modern Chat", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void saveCurrentSettingsAsNewProfile() {
        // suggest a name: active or “profile-copy”
        String suggested = profileService.getActiveProfileName()
            .map(n -> n + "-copy")
            .orElse("modernchat-profile");

        String input = (String) JOptionPane.showInputDialog(
            this,
            "Enter a new profile name (will create <name>.json):",
            "Save As…",
            JOptionPane.PLAIN_MESSAGE,
            null,
            null,
            suggested
        );
        if (input == null) return; // cancelled

        String name = sanitizeProfileName(input);
        if (name.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                "Profile name cannot be empty.", "Modern Chat", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (rejectBuiltInName(name)) return;

        // enforce "new" unless the user explicitly agrees to overwrite
        boolean exists;
        try {
            exists = profileService.profileExists(name);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to save profile:\n" + ex.getMessage(),
                "Modern Chat", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (exists) {
            int choice = JOptionPane.showConfirmDialog(
                this,
                "Profile \"" + name + "\" already exists.\nDo you want to overwrite it?",
                "Profile Exists",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE
            );
            if (choice != JOptionPane.OK_OPTION) return;
            // user agreed to overwrite -> fall back to "Save Current"
            try {
                profileService.saveCurrentToProfile(configManager, name);
                loadProfilesIntoList();
                list.setSelectedValue(name, true);
                JOptionPane.showMessageDialog(this,
                    "Overwrote profile: " + name, "Modern Chat", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Failed to save profile:\n" + ex.getMessage(),
                    "Modern Chat", JOptionPane.ERROR_MESSAGE);
            }
            return;
        }

        // create a brand-new file
        try {
            profileService.saveCurrentAsNewProfile(configManager, name);
            loadProfilesIntoList();
            list.setSelectedValue(name, true);
            JOptionPane.showMessageDialog(this,
                "Saved new profile: " + name, "Modern Chat", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to save profile:\n" + ex.getMessage(),
                "Modern Chat", JOptionPane.ERROR_MESSAGE);
        }
    }

    private boolean rejectBuiltInName(String name) {
        if (!ProfileService.isBuiltIn(name)) return false;

        JOptionPane.showMessageDialog(this,
            "\"" + name + "\" is a built-in design and can't be changed.\nPlease choose another name.",
            "Modern Chat", JOptionPane.WARNING_MESSAGE);
        return true;
    }

    /**
     * Let the player pick the Spam Filter plugin's folder and merge its lists
     * into ours. Uses Filepath.Chooser, the Plugin Hub sanctioned file picker.
     */
    private void importSpamList() {
        List<Filepath> picked = new Filepath.Chooser()
            .setIsOpen()
            .setAcceptsDirectories()
            .setFileHidingEnabled(false) // .runelite is hidden on macOS/Linux
            .setDialogTitle("Select your .runelite/" + SpamFilterService.SPAMFILTER_DIR + " folder")
            .showDialog(this);
        if (picked == null || picked.isEmpty()) return; // cancelled

        SpamFilterService.ImportResult result;
        try {
            result = spamFilterService.importCorpus(picked.get(0));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                "Failed to import spam list:\n" + ex.getMessage(),
                "Modern Chat", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (!result.isFoundSpamFile() && !result.isFoundHamFile()) {
            JOptionPane.showMessageDialog(this,
                "No spam lists found in that folder.\n"
                    + "Pick the \"" + SpamFilterService.SPAMFILTER_DIR + "\" folder inside your .runelite folder.",
                "Modern Chat", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JOptionPane.showMessageDialog(this,
            "Imported " + result.getSpamAdded() + " spam and "
                + result.getHamAdded() + " not-spam entries.",
            "Modern Chat", JOptionPane.INFORMATION_MESSAGE);
    }

    /** keep filenames friendly: letters, numbers, dash/underscore; collapse spaces to dash */
    private static String sanitizeProfileName(String in) {
        String s = in.trim().replaceAll("\\s+", "-");
        s = s.replaceAll("[^A-Za-z0-9_\\-.]", "");
        // avoid hidden dotfiles or just ".json"
        if (s.equalsIgnoreCase(".json"))
            s = "profile";
        // strip trailing ".json" if user typed it
        if (s.toLowerCase(Locale.ROOT).endsWith(".json"))
            s = s.substring(0, s.length() - 5);
        return s;
    }

    /** Marks the built-in designs in the profile list. */
    private static final class ProfileRenderer extends DefaultListCellRenderer
    {
        private final JPanel row = new JPanel(new BorderLayout());
        private final JLabel tag = new JLabel("Built-in");

        private ProfileRenderer() {
            tag.setFont(FontManager.getRunescapeSmallFont());
            tag.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
            tag.setBorder(new EmptyBorder(0, 6, 0, 6));
            row.add(tag, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean selected, boolean focused) {
            super.getListCellRendererComponent(list, value, index, selected, focused);
            row.add(this, BorderLayout.CENTER);
            row.setBackground(getBackground());
            tag.setVisible(ProfileService.isBuiltIn(String.valueOf(value)));
            return row;
        }
    }
}
