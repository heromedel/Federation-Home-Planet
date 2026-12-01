package homeplanet.ui;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import homeplanet.core.HomePlanet;
import homeplanet.model.Words;

/**
 * Settings, in four tabs: General (folders, launching, mods, audio), Rules (the game mode, the rules, after a final
 * victory), Records (the station and ship logs, shown in the page; the debug log folder and debug logging) and About.
 * Nothing changes until OK; OK writes the cfg file.
 */
public class SettingsDialog extends JDialog {

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SettingsDialog.class);
	private File saves = HomePlanet.save_location;
	private File game = HomePlanet.datsPath;
	private final JLabel savesLabel = new JLabel();
	private final JLabel gameLabel = new JLabel();
	private final JLabel slipLabel = new JLabel();
	/** The Records tab's place among the tabs (General, Rules, Folders, Mods, Records, About). */
	private static final int RECORDS_TAB = 4;
	private final JCheckBox steamBox = new JCheckBox("Launch FTL through Steam", HomePlanet.launchThroughSteam);
	/** heromedel's words (5.29): FTL docked in the station window, Windows only. */
	private final JCheckBox dockBox = new JCheckBox("Option to Play FTL, docked in the station window, at", homeplanet.core.FtlDock.optionOn());
	private final javax.swing.JComboBox<String> dockSize = new javax.swing.JComboBox<String>(homeplanet.core.FtlDock.SIZES);
	private final javax.swing.JComboBox<String> dockHow = new javax.swing.JComboBox<String>(homeplanet.core.FtlDock.HOW);
	/** Attached chosen: what the list shows, unless Gaming Mode fixed it there (the player's own choice kept for Desktop Mode). */
	private boolean attachedPicked() { return dockHow.isEnabled() ? dockHow.getSelectedIndex() == 1 : homeplanet.core.FtlDock.attachedChosen(); }
	/** FTL's -directx switch (heromedel, 5.64), beside the docked option: Windows only. */
	private final JCheckBox directxBox = new JCheckBox("Launch FTL with DirectX", HomePlanet.launchDirectX);
	/** The screen FTL is set to for a launch outside the dock (heromedel, 5.80), in FTL's own words: Windows only, like docking. */
	private final JCheckBox videoBox = new JCheckBox("Undocked launches: set FTL's Fullscreen to", homeplanet.core.FtlDock.videoChosen());
	private final javax.swing.JComboBox<String> fullscreenBox = new javax.swing.JComboBox<String>(homeplanet.core.FtlDock.FULLSCREEN_MODES);
	private final JCheckBox vsyncBox = new JCheckBox("and Vertical Sync", homeplanet.core.FtlDock.vsyncChosen());
	private final RuleBoxes rules = new RuleBoxes();
	private final JCheckBox borderlessBox = new JCheckBox("Borderless full screen: the station fills the screen, with no title bar (F11 or Alt+Enter switches it any time)", Boolean.parseBoolean(HomePlanet.config.getProperty(MainFrame.CFG_BORDERLESS, "false")));
	private final JCheckBox musicBox = new JCheckBox("Play title music while the game is not open", homeplanet.core.Music.enabled);
	// crew names (heromedel and McCarthy, 6.33): each race's own list, and how humans are named
	private static final String[] LISTS_ON_OFF = {"On", "Off"}, HUMAN_GEN = {"Normal", "First Names Only", "First and Last Always"};
	private static final String[] HUMAN_GEN_CFG = {homeplanet.parser.CrewNames.NORMAL, homeplanet.parser.CrewNames.FIRST, homeplanet.parser.CrewNames.FIRST_LAST};
	private final javax.swing.JComboBox<String> namesBox = new javax.swing.JComboBox<String>(LISTS_ON_OFF), humanGenBox = new javax.swing.JComboBox<String>(HUMAN_GEN);
	private static final String[] ENGI = {"Prefix", "Append", "None"};
	private static final String[] ENGI_CFG = {homeplanet.parser.CrewNames.PREFIX, homeplanet.parser.CrewNames.APPEND, homeplanet.parser.CrewNames.NONE};
	private final javax.swing.JComboBox<String> engiBox = new javax.swing.JComboBox<String>(ENGI);
	/** How the station speaks of a ship (6.42, heromedel): her, him or it. */
	private final javax.swing.JComboBox<String> pronounBox = new javax.swing.JComboBox<String>(Words.SHIP_PRONOUNS);
	private final JCheckBox debugBox = new JCheckBox("Debug logging", HomePlanet.debugLogging);
	/** Where the manual opens: On, a window of the station's own; Off, the browser or text editor. */
	private final javax.swing.JComboBox<String> manualIn = new javax.swing.JComboBox<String>(new String[] {"On", "Off"});
	private boolean savesChanged = false;
	/** After a final victory: Nothing, Choice or Museum, and the museum's reward (the fleet in use has its own; 6.47). */
	private final VictoryRules victory = new VictoryRules();
	private final JLabel victoryHeading = new JLabel();
	private final String commanderWas = homeplanet.comm.Commander.name() == null ? "" : homeplanet.comm.Commander.name();
	private final javax.swing.JTextField commanderField = new javax.swing.JTextField(commanderWas, 18);
	private final JCheckBox shipTradeBox = new JCheckBox("Immersive careers: allow trading whole ships (with a career that allows it too; Sandbox fleets always may)", HomePlanet.immersiveShipTrading);
	private final JCheckBox popupBox = new JCheckBox("Priority messages from other commanders pop up (off: they go to the inbox, marked priority)", HomePlanet.longRangePopups);
	private final JCheckBox anyLevelBox = new JCheckBox("Immersive careers: allow trading with any Immersive level: Easy, Normal, Hard, Custom (when the other allows it too)", HomePlanet.immersiveAnyLevel);

	/** Shows the dialog. Returns true if the saves folder changed (so the Space Dock should reload). */
	public static boolean open(java.awt.Component owner) {
		Window w = owner == null ? null : SwingUtilities.getWindowAncestor(owner);
		SettingsDialog d = new SettingsDialog(w);
		d.setVisible(true);
		return d.savesChanged;
	}
	/** Settings on the Records page, this crew member's career open in the Crew Log (a crew popup's Crew Log..., 5.41). */
	public static void openCrewLog(java.awt.Component owner, int crewId) {
		Window w = owner == null ? null : owner instanceof Window ? (Window) owner : SwingUtilities.getWindowAncestor(owner);
		SettingsDialog d = new SettingsDialog(w);
		d.tabsShown.setSelectedIndex(RECORDS_TAB);
		d.records.showCrew(crewId);
		d.setVisible(true);
	}
	private javax.swing.JTabbedPane tabsShown;
	private LogViewer records;

	private SettingsDialog(Window owner) {
		super(owner, "Settings", ModalityType.APPLICATION_MODAL);
		// six tabs (heromedel, 5.70): General (the settings), Rules, Folders (places, not settings), Mods, Records, About; built in
		// the order the code grew in (General, Folders, Mods, Rules, Records, About), a method each (7.02)
		JPanel general = generalPage(owner), foldersPage = foldersPage(owner), modsPage = modsPage(owner), rulesPage = rulesPage(owner),
				recordsPage = recordsPage(owner), aboutPage = aboutPage(owner);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		JButton ok = new JButton("OK");
		JButton cancel = new JButton("Cancel");
		ok.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { apply(); }
		});
		cancel.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { dispose(); }
		});
		buttons.add(ok);
		buttons.add(cancel);
		getRootPane().setDefaultButton(ok);

		refreshLabels();
		javax.swing.JTabbedPane tabs = new javax.swing.JTabbedPane();
		JPanel[] pages = {general, rulesPage, foldersPage, modsPage, recordsPage, aboutPage};
		String[] names = {"General", "Rules", "Folders", "Mods", "Records", "About"};
		for (int i = 0; i < pages.length; i++) {
			JPanel holder = new JPanel(new BorderLayout());
			holder.add(pages[i], BorderLayout.NORTH); // each page at the top of its tab
			tabs.addTab(names[i], holder);
		}
		final javax.swing.JTabbedPane t = tabs;
		tabsShown = tabs;
		final java.awt.Color normal = new java.awt.Color(220, 228, 235); // as the theme draws the others
		javax.swing.event.ChangeListener mark = new javax.swing.event.ChangeListener() { // the open tab's name in dark on its light tab
			public void stateChanged(javax.swing.event.ChangeEvent e) {
				for (int i = 0; i < t.getTabCount(); i++) t.setForegroundAt(i, i == t.getSelectedIndex() ? new java.awt.Color(20, 28, 40) : normal);
			}
		};
		tabs.addChangeListener(mark);
		mark.stateChanged(null);
		getContentPane().add(ScreenFit.wrap(tabs, 120, owner), BorderLayout.CENTER); // scrolls on a short screen
		getContentPane().add(buttons, BorderLayout.SOUTH);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		pack();
		setResizable(false);
		setLocationRelativeTo(owner);
		ScreenFit.keepOnScreen(this); // all of it on its screen, never under the taskbar
	}

	/** The General tab: the commander, the ship pronoun, launching, the docked FTL, the manual, music and debug logging. */
	private JPanel generalPage(Window owner) {
		JPanel body = page();
		GridBagConstraints c = constraints();
		heading(body, c, "Commander");
		JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		JLabel nameLabel = new JLabel("Name:");
		nameLabel.setPreferredSize(new java.awt.Dimension(103, nameLabel.getPreferredSize().height));
		nameRow.add(nameLabel);
		nameRow.add(commanderField);
		JLabel nameNote = new JLabel("   How other commanders know you over Long Range Comm. (your rank goes in front)");
		nameNote.setForeground(MenuTheme.GREY_GREEN);
		nameRow.add(nameNote);
		commanderField.setToolTipText("Up to " + homeplanet.comm.Commander.MAX + " letters, numbers, spaces and ' - . (your rank goes in front of it)");
		body.add(nameRow, next(c));

		heading(body, c, "Launching");
		body.add(steamBox, next(c));
		JLabel cloud = new JLabel("<html><div style='width:560px; color:" + MenuTheme.HTML_ORANGE + "'>Steam version: turn off Steam Cloud for FTL (in your Steam library, right-click FTL, Properties, General). "
				+ "With it on, Steam can bring back a docked ship as a copy, or an old FTL profile.</div></html>");
		cloud.setBorder(BorderFactory.createEmptyBorder(0, 24, 4, 0));
		body.add(cloud, next(c));
		if (homeplanet.core.FtlDock.supported()) {
			boolean windows = System.getProperty("os.name", "").startsWith("Windows"); // -directx is Windows' own (7.14: docking on Linux too)
			JPanel dockRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
			dockBox.setToolTipText("<html><font color='" + MenuTheme.HTML_ORANGE + "'>(Experimental)</font> Adds an icon beside Launch FTL on the Space Dock: FTL plays in a frame in the station's window,"
					+ "<br>with the inbox, the reputation and the station's buttons beside it. FTL is set to windowed for it.</html>");
			dockSize.setSelectedItem(HomePlanet.config.getProperty(homeplanet.core.FtlDock.CFG_SIZE, homeplanet.core.FtlDock.SIZES[0]));
			dockSize.setToolTipText("FTL's size in the frame (the station's window grows to hold it, if the screen has room)");
			dockRow.add(dockBox);
			dockRow.add(javax.swing.Box.createHorizontalStrut(6));
			dockRow.add(dockSize);
			boolean gaming = homeplanet.core.FtlDock.gamingMode();
			dockHow.setSelectedIndex(homeplanet.core.FtlDock.attachedChosen() || gaming ? 1 : 0);
			dockHow.setEnabled(!gaming); // Gaming Mode shows one window: attached is the only way there (7.17)
			dockHow.setToolTipText("<html>As its own window: FTL kept over the station's window by the station.<br>"
					+ "Attached (testing): FTL's window belongs to the station's, so it stays over it and the station's popups come over both.</html>");
			dockRow.add(javax.swing.Box.createHorizontalStrut(6));
			dockRow.add(dockHow);
			dockRow.add(javax.swing.Box.createHorizontalStrut(8));
			JLabel experimental = new JLabel("(Experimental)"); // heromedel, 5.38
			experimental.setForeground(MenuTheme.ORANGE);
			experimental.setToolTipText(dockBox.getToolTipText());
			dockRow.add(experimental);
			body.add(dockRow, next(c));
			if (gaming) {
				JLabel deck = new JLabel("Steam Deck Gaming Mode: FTL docks attached, and a docked launch starts FTL through the station instead of Steam.");
				deck.setForeground(MenuTheme.GREY_GREEN);
				deck.setBorder(BorderFactory.createEmptyBorder(0, 24, 4, 0));
				body.add(deck, next(c));
			}
			if (windows) {
				directxBox.setToolTipText("<html>FTL draws with Direct3D instead of OpenGL (its own -directx switch).<br>"
						+ "On some PCs FTL in a window, docked included, loads much faster with it.</html>");
				JPanel directxRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
				directxRow.add(directxBox);
				JLabel directxNote = new JLabel("   (may speed up load times in windowed or docked mode)"); // heromedel, 5.71
				directxNote.setForeground(MenuTheme.GREY_GREEN);
				directxNote.setToolTipText(directxBox.getToolTipText());
				directxRow.add(directxNote);
				body.add(directxRow, next(c));
				JLabel steamDirectx = new JLabel("<html><div style='width:560px; color:" + MenuTheme.HTML_GREY_GREEN + "'>If also launching through Steam: Steam may ask each time before passing -directx on. "
						+ "To skip the question: in your Steam library, right-click FTL, choose Properties, then General, and type -directx under Launch Options. "
						+ "Leave this box off then: Steam adds it every time by itself.</div></html>"); // heromedel's words, 5.72
				steamDirectx.setBorder(BorderFactory.createEmptyBorder(0, 24, 4, 0));
				body.add(steamDirectx, next(c));
			}
			JPanel videoRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
			String videoTip = "<html>Written into FTL's own settings each time the station launches it outside the dock, as FTL's Options name them.<br>"
					+ "Not for docked play: docked, FTL always runs in a window. Unticked, FTL starts as you last set it.</html>";
			fullscreenBox.setSelectedIndex(homeplanet.core.FtlDock.fullscreenChosen());
			for (javax.swing.JComponent x : new javax.swing.JComponent[] {videoBox, fullscreenBox, vsyncBox}) x.setToolTipText(videoTip);
			final Runnable videoOn = new Runnable() { public void run() { fullscreenBox.setEnabled(videoBox.isSelected()); vsyncBox.setEnabled(videoBox.isSelected()); } };
			videoBox.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { videoOn.run(); } });
			videoOn.run();
			videoRow.add(videoBox);
			videoRow.add(javax.swing.Box.createHorizontalStrut(6));
			videoRow.add(fullscreenBox);
			videoRow.add(javax.swing.Box.createHorizontalStrut(10));
			videoRow.add(vsyncBox);
			body.add(videoRow, next(c));
		} else { // shown, not hidden, so the option isn't searched for (7.16)
			dockBox.setText("Option to Play FTL, docked in the station window"); // no size to choose
			dockBox.setEnabled(false);
			body.add(dockBox, next(c));
			JLabel why = new JLabel("Not available here: playing FTL docked needs Windows, or a Linux desktop that runs X11 programs.");
			why.setForeground(MenuTheme.GREY_GREEN);
			why.setBorder(BorderFactory.createEmptyBorder(0, 24, 4, 0));
			body.add(why, next(c));
		}

		heading(body, c, "Station");
		body.add(borderlessBox, next(c));
		body.add(musicBox, next(c));
		pronounBox.setSelectedItem(Words.shipPronoun());
		manualIn.setSelectedIndex(ManualWindow.inStation() ? 0 : 1);
		pronounBox.setToolTipText("How The Home Planet Station speaks of a ship in its messages, letters and logs: \"her crew\", \"his crew\" or \"its crew\"");
		body.add(labelled("Ship Pronoun:", pronounBox), next(c));

		heading(body, c, "Crew Names");
		namesBox.setSelectedIndex(homeplanet.parser.CrewNames.listsOn() ? 0 : 1);
		humanGenBox.setSelectedIndex(java.util.Arrays.asList(HUMAN_GEN_CFG).indexOf(homeplanet.parser.CrewNames.humanGen()));
		namesBox.setToolTipText("On: the crew The Home Planet Station brings aboard are named from their own race's list (lore/names). Off: every race has FTL's names, as FTL gives them. Crew already aboard keep theirs. Each fleet keeps its own: Sandbox Mode, and every Immersive career (on unless changed)");
		final String[] genTips = {
				"Normal: as FTL names them. FTL's names sometimes have a last name and sometimes don't; with the lists on, about half of humans get one",
				"First Names Only: a first name alone (with the lists off, FTL's names cut to their first word)",
				"First and Last Always: a first and a last name (with the lists off, a one-word FTL name borrows a last name from FTL's others)"};
		final String genAll = "How humans are named. With the name lists off, every race has FTL's human names, so this applies to every race";
		humanGenBox.setToolTipText("<html>" + genAll + "<br>" + genTips[humanGenBox.getSelectedIndex()] + "</html>");
		humanGenBox.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { humanGenBox.setToolTipText("<html>" + genAll + "<br>" + genTips[humanGenBox.getSelectedIndex()] + "</html>"); } });
		humanGenBox.setRenderer(new javax.swing.DefaultListCellRenderer() { // each choice explains itself in the open list
			@Override public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value, int index, boolean selected, boolean focus) {
				java.awt.Component comp = super.getListCellRendererComponent(list, value, index, selected, focus);
				if (index >= 0 && index < genTips.length) list.setToolTipText(selected ? genTips[index] : list.getToolTipText());
				return comp;
			}
		});
		body.add(labelled("Custom Name Lists Per Race:", namesBox), next(c));
		body.add(labelled("Human Name Gen:", humanGenBox), next(c));
		engiBox.setSelectedIndex(java.util.Arrays.asList(ENGI_CFG).indexOf(homeplanet.parser.CrewNames.engiTranslate()));
		engiBox.setToolTipText("<html>The Engi's name lists write an English word in hex. Prefix: Byte 4279-7465. Append: 4279-7465 Byte. None: 4279-7465.<br>"
				+ "Only with the name lists on (the Engi have FTL's names without them)</html>");
		engiBox.setEnabled(namesBox.getSelectedIndex() == 0);
		namesBox.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { engiBox.setEnabled(namesBox.getSelectedIndex() == 0); } });
		body.add(labelled("Engi Translate:", engiBox), next(c));

		shipTradeBox.setToolTipText("Sandbox fleets always may. A ship traded in arrives commissioned, and only what " + Words.she() + " does in your fleet counts toward letters, rewards and achievements");
		anyLevelBox.setToolTipText("Off: your career trades only with careers of its own difficulty");
		heading(body, c, "Long Range Comm.");
		body.add(shipTradeBox, next(c));
		body.add(anyLevelBox, next(c));
		popupBox.setToolTipText("A commander can tick Priority on a message to you; at most one pops up a minute from each, whatever this says");
		body.add(popupBox, next(c));
		JPanel blockRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		final JLabel blockedLabel = new JLabel();
		final JButton unblockBtn = new JButton("Blocked commanders...");
		unblockBtn.setToolTipText("Commanders whose hails go unanswered: unblock them here");
		final Runnable showBlocked = new Runnable() {
			public void run() {
				int n = homeplanet.comm.Blocks.list().size();
				blockedLabel.setText("   " + (n == 0 ? "Nobody is blocked." : n == 1 ? "1 commander blocked." : n + " commanders blocked."));
				unblockBtn.setEnabled(n > 0);
			}
		};
		unblockBtn.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { unblock(); showBlocked.run(); } });
		blockedLabel.setForeground(MenuTheme.GREY_GREEN);
		showBlocked.run();
		blockRow.add(unblockBtn);
		blockRow.add(blockedLabel);
		body.add(blockRow, next(c));
		return body;
	}

	/** The Folders tab: where FTL, its saves and Slipstream are (places, not settings). */
	private JPanel foldersPage(Window owner) {
		JPanel body = page();
		GridBagConstraints c = constraints();
		heading(body, c, "Folders");
		body.add(folderRow("Saves folder:", savesLabel, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = HomePlanet.promptForSavePath();
				if (f != null && homeplanet.core.StationLock.inUse(f)) { // another copy of the station works on those saves (5.45)
					JOptionPane.showMessageDialog(SettingsDialog.this, homeplanet.core.StationLock.inUseMessage(f), "Already open", JOptionPane.WARNING_MESSAGE);
					return;
				}
				if (f != null) { saves = f; refreshLabels(); }
			}
		}), next(c));
		body.add(folderRow("Game folder:", gameLabel, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = HomePlanet.promptForFtlPath();
				if (f != null) { game = f; refreshLabels(); }
			}
		}), next(c));
		body.add(folderRow("Slipstream folder:", slipLabel, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				String old = HomePlanet.config.getProperty(homeplanet.core.Slipstream.CFG_DIR);
				HomePlanet.config.remove(homeplanet.core.Slipstream.CFG_DIR);
				java.io.File d = homeplanet.core.Slipstream.locate(SettingsDialog.this);
				if (d == null && old != null) HomePlanet.config.setProperty(homeplanet.core.Slipstream.CFG_DIR, old); // cancelled: keep the old one
				refreshLabels();
			}
		}), next(c));
		JPanel openRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		openRow.setBorder(BorderFactory.createEmptyBorder(16, 0, 0, 0)); // a line's space between changing the folders and opening them (heromedel, 6.07)
		JButton openSaves = new JButton("Open saves folder");
		openSaves.setToolTipText("Open the saves folder in Windows Explorer");
		openSaves.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { openFolder(saves); }
		});
		JButton openStation = new JButton("Open the station's folder");
		openStation.setToolTipText("Open The Home Planet Station's own folder (the shipyard, the Junkyard, the Cargo Hold, memorials and records, the logs) in Windows Explorer: for backups, or a look around");
		openStation.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { openFolder(homeplanet.vault.Vault.get().root); }
		});
		JButton openJunk = new JButton("Open Junkyard");
		openJunk.setToolTipText("Open the Junkyard folder (decommissioned ships) in Windows Explorer");
		openJunk.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File junk = homeplanet.vault.Vault.get().junkyardDir();
				if (!junk.isDirectory() || homeplanet.vault.Vault.get().junked().isEmpty()) {
					JOptionPane.showMessageDialog(SettingsDialog.this, "The Junkyard is empty. No ship has been decommissioned yet.",
							"Open Junkyard", JOptionPane.INFORMATION_MESSAGE);
					return;
				}
				openFolder(junk);
			}
		});
		openRow.add(openSaves);
		openRow.add(javax.swing.Box.createHorizontalStrut(8));
		openRow.add(openStation);
		openRow.add(javax.swing.Box.createHorizontalStrut(8));
		openRow.add(openJunk);
		JButton openHold = new JButton("Open Cargo Hold");
		openHold.setToolTipText("Open the Cargo Hold's folder (what it holds, its crew's files, its stored systems, its earlier versions) in Windows Explorer");
		openHold.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { openFolder(homeplanet.vault.Vault.get().cargoHoldDir()); }
		});
		openRow.add(javax.swing.Box.createHorizontalStrut(8));
		openRow.add(openHold);
		body.add(openRow, next(c));
		// the station's other places (5.86): a folder each, as the player browses them
		JPanel placesRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		placesRow.add(placeButton("Open Shipyard", "Open the shipyard (the ships at the Space Dock, a folder each: " + Words.her() + " record, " + Words.her() + " save, " + Words.her() + " log, " + Words.her() + " crew, " + Words.her() + " earlier versions) in Windows Explorer",
				"shipyard"));
		placesRow.add(javax.swing.Box.createHorizontalStrut(8));
		placesRow.add(placeButton("Open Memorials and Records", "Open the memorials and records (the ships and crew who have left the fleet, remembered) in Windows Explorer",
				"memorials_and_records"));
		placesRow.add(javax.swing.Box.createHorizontalStrut(8));
		placesRow.add(placeButton("Open Expeditions", "Open the expeditions' folder (the sectors on offer, the crew away) in Windows Explorer",
				"expeditions"));
		placesRow.add(javax.swing.Box.createHorizontalStrut(8));
		placesRow.add(placeButton("Open Station Logs", "Open the station's own logs (every entry The Home Planet Station has written) in Windows Explorer",
				"logs"));
		body.add(placesRow, next(c));
		// FTL's own log (heromedel, 6.02): FTL.log, in FTL's folder beside FTLGame.exe, begun afresh each time FTL starts
		JPanel ftlRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		ftlRow.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		JButton ftlLogs = new JButton("Open FTL Logs");
		ftlLogs.setToolTipText("Open FTL's own folder, where FTL writes its log (FTL.log, begun afresh each time FTL starts), in Windows Explorer");
		ftlLogs.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File dir = game != null ? game : HomePlanet.datsPath; // the Game folder as chosen here
				if (dir == null || !dir.isDirectory()) {
					JOptionPane.showMessageDialog(SettingsDialog.this, "The Home Planet Station doesn't know where FTL is yet. Choose the Game folder above, then try again.", "FTL Logs", JOptionPane.INFORMATION_MESSAGE);
					return;
				}
				if (!new File(dir, "FTL.log").isFile())
					JOptionPane.showMessageDialog(SettingsDialog.this, "FTL hasn't written its log here yet: FTL.log appears in this folder once FTL has been started.", "FTL Logs", JOptionPane.INFORMATION_MESSAGE);
				openFolder(dir);
			}
		});
		ftlRow.add(ftlLogs);
		body.add(ftlRow, next(c));
		return body;
	}

	/** The Mods tab: the companion mod, Slipstream and the blueprints of your own. */
	private JPanel modsPage(Window owner) {
		JPanel body = page();
		GridBagConstraints c = constraints();
		heading(body, c, "Mods");
		JLabel modsNote = new JLabel("<html><div style='width:600px'>Your blueprints and designs reach FTL as the Federation Home Planet Mod, sent to FTL via Slipstream. "
				+ "Patch after changing a design or a remodel, and whenever the station says a patch is needed: FTL must be closed, and it starts with the new blueprints the next time it runs.<br><br>"
				+ "Other mods work the same way: drop an .ftl file into Slipstream's mods folder, and it can be ticked in the patch window to be sent along with the station's own mod. "
				+ "<font color='" + MenuTheme.HTML_GREY_GREEN + "'>Slipstream's folder is set on the Folders tab.</font></div></html>");
		modsNote.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
		body.add(modsNote, next(c));
		JPanel modRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		JButton patchBtn = new JButton("Patch mods...");
		patchBtn.setToolTipText("Choose which mods to send to FTL; Slipstream carries them (the Federation Home Planet Mod is always included)");
		patchBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { PatchDialog.open(SettingsDialog.this); }
		});
		JButton modsBtn = new JButton("Open mods folder");
		modsBtn.setToolTipText("Open Slipstream's mods folder in Windows Explorer (drop new .ftl files there)");
		modsBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				java.io.File d = homeplanet.core.Slipstream.locate(SettingsDialog.this);
				if (d != null) openFolder(homeplanet.core.Slipstream.modsDir(d));
			}
		});
		modRow.add(patchBtn);
		modRow.add(javax.swing.Box.createHorizontalStrut(8));
		JButton starterBtn = new JButton("Blueprints...");
		starterBtn.setToolTipText("Your own blueprints (remodels and designs): which can be commissioned, and their names and starting loadouts");
		starterBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { starterShips(); }
		});
		modRow.add(starterBtn);
		modRow.add(javax.swing.Box.createHorizontalStrut(8));
		modRow.add(modsBtn);
		body.add(modRow, next(c));
		return body;
	}

	/** The Rules tab: the game mode and its rules. */
	private JPanel rulesPage(Window owner) {
		JPanel body = page();
		GridBagConstraints c = constraints();
		heading(body, c, "Game mode and rules");
		rules.addTo(body, c);

		victoryHeading.setFont(MenuTheme.HEADING_FONT);
		victoryHeading.setForeground(MenuTheme.GOLD);
		victoryHeading.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
		body.add(victoryHeading, next(c));
		body.add(victory, next(c)); // with its note and Rescued Ships moved to Hard (6.53)
		rules.afterFleetChange = new Runnable() { public void run() { refreshVictory(); } };
		refreshVictory();
		return body;
	}

	/** The Records tab: the logs and the feedback form. */
	private JPanel recordsPage(Window owner) {
		JPanel body = page();
		GridBagConstraints c = constraints();
		heading(body, c, "Records");
		final LogViewer logViewer = new LogViewer();
		records = logViewer;
		body.add(logViewer, next(c)); // the station log, the ships' logs and the debug log, shown here (never in a text editor)
		// under the viewer, one row: the folders and the debug toggle
		JPanel folderRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		JButton recordsStation = new JButton("Open Station Folder");
		recordsStation.setToolTipText("The fleet in use's own folder: its station log, and a folder for each ship's records");
		recordsStation.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { openFolder(homeplanet.vault.Vault.get().root); }
		});
		JButton openLogs = new JButton("Debug Log Folder");
		openLogs.setToolTipText("The program's own logs (one file per run): what to send along with a bug report");
		openLogs.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File d = HomePlanet.logDir();
				if (d == null || !d.isDirectory()) { JOptionPane.showMessageDialog(SettingsDialog.this, "No log folder could be made beside Federation Home Planet.jar.", "Logs", JOptionPane.INFORMATION_MESSAGE); return; }
				openFolder(d);
			}
		});
		folderRow.add(recordsStation);
		folderRow.add(javax.swing.Box.createHorizontalStrut(8));
		folderRow.add(openLogs);
		folderRow.add(javax.swing.Box.createHorizontalStrut(14));
		folderRow.add(debugBox);
		folderRow.add(javax.swing.Box.createHorizontalStrut(14));
		folderRow.add(feedbackButton());
		body.add(folderRow, next(c));
		JLabel debugNote = new JLabel("<html><div style='width:560px'><font color='" + MenuTheme.HTML_GREY_GREEN + "'>The program's own logs, one per run: "
				+ "send them along with a bug report. Debug logging adds detail to them. " + FEEDBACK_LINE + "</font></div></html>");
		debugNote.setBorder(BorderFactory.createEmptyBorder(2, 0, 4, 0));
		body.add(debugNote, next(c));
		return body;
	}

	/** The About tab: the version, the credits and the feedback form. */
	private JPanel aboutPage(Window owner) {
		JPanel body = page();
		GridBagConstraints c = constraints();
		heading(body, c, "About");
		JLabel credit = new JLabel("<html>" + HomePlanet.APP_NAME + " " + HomePlanet.APP_VERSION + "  -  GPL-2.0.  Designed and Produced by heromedel<br><br>" // three lines, a gap between each (heromedel, 6.86), not one off the edge (6.22)
				+ "Inspired by and originally built upon ManApart's FTL Homeworld.<br><br>"
				+ "Makes use of the save parser from Vhati's FTL Profile Editor</html>");
		credit.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		body.add(credit, next(c));
		// heromedel's line is now the credit's first line (6.86, his words); the buttons are on a line of their own beneath it
		JPanel about = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		JButton loreBtn = new JButton("Lore...");
		loreBtn.setToolTipText("A transmission from The Federation Home Planet");
		loreBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { showLore(); }
		});
		about.add(loreBtn);
		about.add(javax.swing.Box.createHorizontalStrut(8));
		JButton creditsBtn = new JButton("Credits...");
		creditsBtn.setToolTipText("Who made what, and what is bundled");
		creditsBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { showBundledText("CREDITS.md", "Credits"); }
		});
		about.add(creditsBtn);
		about.add(javax.swing.Box.createHorizontalStrut(8));
		JButton licenceBtn = new JButton("Licence...");
		licenceBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { showBundledText("LICENSE", "Licence (GPL-2.0)"); }
		});
		about.add(licenceBtn);
		about.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		body.add(about, next(c));
		// the manual, in the station or outside it (heromedel, 6.73)
		heading(body, c, "User Manual");
		JPanel manualRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		JButton manualHtml = new JButton("Html");
		manualHtml.setToolTipText("The manual with its pictures");
		manualHtml.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { ManualWindow.open(SettingsDialog.this, true, manualIn.getSelectedIndex() == 0); }
		});
		manualRow.add(manualHtml);
		manualRow.add(javax.swing.Box.createHorizontalStrut(8));
		JButton manualText = new JButton("Text");
		manualText.setToolTipText("The manual as plain text");
		manualText.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { ManualWindow.open(SettingsDialog.this, false, manualIn.getSelectedIndex() == 0); }
		});
		manualRow.add(manualText);
		manualRow.add(javax.swing.Box.createHorizontalStrut(16));
		JLabel manualInLabel = new JLabel("Open in The Home Planet Station:  ");
		manualIn.setToolTipText("On: the manual opens in a window of the station's own. Off: in your web browser (Html) or text editor (Text)");
		manualInLabel.setToolTipText(manualIn.getToolTipText());
		manualRow.add(manualInLabel);
		manualRow.add(manualIn);
		manualRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		body.add(manualRow, next(c));
		JPanel updateRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		updateRow.setBorder(BorderFactory.createEmptyBorder(16, 0, 0, 0)); // a line of space between the credits and these (heromedel, 5.80)
		JButton updateBtn = new JButton("Check for Updates...");
		updateBtn.setToolTipText("Ask The Federation Home Planet for newer construction plans (the main branch on GitHub)");
		updateBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { checkForUpdates(); }
		});
		updateRow.add(updateBtn);
		updateRow.add(javax.swing.Box.createHorizontalStrut(8));
		updateRow.add(feedbackButton()); // the Records tab's own, here too: wherever a player looks (heromedel, 5.30)
		body.add(updateRow, next(c));
		JLabel feedbackNote = new JLabel("<html><div style='width:560px'><font color='" + MenuTheme.HTML_GREY_GREEN + "'>" + FEEDBACK_LINE + "</font></div></html>");
		feedbackNote.setBorder(BorderFactory.createEmptyBorder(2, 0, 4, 0));
		body.add(feedbackNote, next(c));
		return body;
	}


	/** The words under each Send Feedback... button, the same on both tabs. */
	private static final String FEEDBACK_LINE = "Found a bug or have an idea? Send Feedback... opens the form.";
	/** Send Feedback..., one and the same on the Records tab and the About tab (heromedel, 5.30). */
	private JButton feedbackButton() {
		JButton b = new JButton("Send Feedback...");
		b.setToolTipText("Report a bug or share an idea: opens the feedback form in your web browser");
		b.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { Feedback.send(SettingsDialog.this); } });
		return b;
	}

	private void apply() {
		String commander = homeplanet.comm.Commander.clean(commanderField.getText());
		if (!commander.equals(commanderWas)) {
			String why = commander.isEmpty() && !commanderWas.isEmpty() ? "Your commander name can be changed, but not left empty." : homeplanet.comm.Commander.check(commander);
			if (why != null) {
				JOptionPane.showMessageDialog(this, why, "Commander name", JOptionPane.INFORMATION_MESSAGE);
				commanderField.requestFocusInWindow();
				return;
			}
		}
		boolean gameChanged = !game.equals(HomePlanet.datsPath);
		java.util.List<String> changed = new java.util.ArrayList<String>();
		if (shipTradeBox.isSelected() != HomePlanet.immersiveShipTrading) changed.add("Trading immersive ships: " + shipTradeBox.isSelected());
		if (anyLevelBox.isSelected() != HomePlanet.immersiveAnyLevel) changed.add("Trading with any Immersive level: " + anyLevelBox.isSelected());
		HomePlanet.immersiveShipTrading = shipTradeBox.isSelected();
		HomePlanet.immersiveAnyLevel = anyLevelBox.isSelected();
		if (popupBox.isSelected() != HomePlanet.longRangePopups) changed.add("Priority messages pop up: " + popupBox.isSelected());
		HomePlanet.longRangePopups = popupBox.isSelected();
		if (!commander.equals(commanderWas)) {
			changed.add("Commander name: " + commander);
			HomePlanet.config.setProperty(homeplanet.comm.Commander.CFG_NAME, commander); // written with the rest below
		}
		if (!saves.equals(HomePlanet.save_location)) changed.add("Saves folder: " + saves.getPath());
		if (gameChanged) changed.add("Game folder: " + game.getPath());
		if (steamBox.isSelected() != HomePlanet.launchThroughSteam) changed.add("Launch through Steam: " + steamBox.isSelected());
		boolean dockWas = homeplanet.core.FtlDock.optionOn();
		if (homeplanet.core.FtlDock.supported() && dockBox.isSelected() != dockWas) changed.add("Option to Play FTL, docked: " + dockBox.isSelected());
		if (homeplanet.core.FtlDock.supported() && attachedPicked() != homeplanet.core.FtlDock.attachedChosen()) changed.add("FTL docked " + dockHow.getSelectedItem());
		if (homeplanet.core.FtlDock.supported() && directxBox.isSelected() != HomePlanet.launchDirectX) changed.add("Launch FTL with DirectX: " + directxBox.isSelected());
		if (homeplanet.core.FtlDock.supported() && (videoBox.isSelected() != homeplanet.core.FtlDock.videoChosen() || videoBox.isSelected()
				&& (fullscreenBox.getSelectedIndex() != homeplanet.core.FtlDock.fullscreenChosen() || vsyncBox.isSelected() != homeplanet.core.FtlDock.vsyncChosen())))
			changed.add("Undocked launches: " + (videoBox.isSelected() ? "Fullscreen " + fullscreenBox.getSelectedItem() + ", Vertical Sync " + (vsyncBox.isSelected() ? "on" : "off") : "FTL as last set"));
		rules.describeChanges(changed);
		victory.describeChanges(changed);
		if (debugBox.isSelected() != HomePlanet.debugLogging) changed.add("Debug logging: " + debugBox.isSelected());
		if (musicBox.isSelected() != homeplanet.core.Music.enabled) changed.add("Title music: " + musicBox.isSelected());
		if ((namesBox.getSelectedIndex() == 0) != homeplanet.parser.CrewNames.listsOn()) {
			changed.add("Custom Name Lists Per Race: " + namesBox.getSelectedItem());
			homeplanet.parser.CrewNames.set(homeplanet.parser.CrewNames.CFG_LISTS, namesBox.getSelectedIndex() == 0 ? "true" : "false"); // the open fleet's own (6.62)
		}
		if (!ENGI_CFG[engiBox.getSelectedIndex()].equals(homeplanet.parser.CrewNames.engiTranslate())) {
			changed.add("Engi Translate: " + engiBox.getSelectedItem());
			homeplanet.parser.CrewNames.set(homeplanet.parser.CrewNames.CFG_ENGI, ENGI_CFG[engiBox.getSelectedIndex()]);
		}
		if ((manualIn.getSelectedIndex() == 0) != ManualWindow.inStation()) {
			changed.add("Open the manual in The Home Planet Station: " + manualIn.getSelectedItem());
			if (manualIn.getSelectedIndex() == 0) HomePlanet.config.remove(ManualWindow.CFG_IN_STATION); // On is the default: the line only while Off
			else HomePlanet.config.setProperty(ManualWindow.CFG_IN_STATION, "false");
		}
		if (!pronounBox.getSelectedItem().equals(Words.shipPronoun())) {
			changed.add("Ship Pronoun: " + pronounBox.getSelectedItem());
			if (pronounBox.getSelectedIndex() == 0) HomePlanet.config.remove(Words.CFG_SHIP); // her is the default: the line only while him or it
			else HomePlanet.config.setProperty(Words.CFG_SHIP, (String) pronounBox.getSelectedItem());
		}
		if (!HUMAN_GEN_CFG[humanGenBox.getSelectedIndex()].equals(homeplanet.parser.CrewNames.humanGen())) {
			changed.add("Human Name Gen: " + humanGenBox.getSelectedItem());
			homeplanet.parser.CrewNames.set(homeplanet.parser.CrewNames.CFG_HUMAN, HUMAN_GEN_CFG[humanGenBox.getSelectedIndex()]);
		}
		final java.awt.Window frame = getOwner();
		if (frame instanceof MainFrame && borderlessBox.isSelected() != ((MainFrame) frame).isBorderless()) {
			changed.add("Borderless full screen: " + borderlessBox.isSelected());
			final boolean on = borderlessBox.isSelected();
			javax.swing.SwingUtilities.invokeLater(new Runnable() { public void run() { ((MainFrame) frame).setBorderless(on); } }); // once Settings has closed (it closes with the window)
		}
		log.debug("Settings saved: {}", changed.isEmpty() ? "nothing changed" : changed);
		if (!changed.isEmpty()) homeplanet.core.StationLog.entry("SETTINGS", "settings changed", changed, homeplanet.core.Event.of("SETTINGS").details(changed));
		savesChanged = !saves.equals(HomePlanet.save_location);
		if (savesChanged) HomePlanet.changeSavesFolder(saves);
		HomePlanet.datsPath = game;
		HomePlanet.launchThroughSteam = steamBox.isSelected();
		if (homeplanet.core.FtlDock.supported()) {
			homeplanet.core.FtlDock.saveChoices(dockBox.isSelected(), (String) dockSize.getSelectedItem(), attachedPicked(),
					videoBox.isSelected(), fullscreenBox.getSelectedIndex(), vsyncBox.isSelected());
			HomePlanet.launchDirectX = directxBox.isSelected();
			if (dockWas && !dockBox.isSelected()) { // FTL's own fullscreen setting back, unless the player has changed it since
				try { homeplanet.core.FtlDock.restoreSettings(); }
				catch (java.io.IOException e) { HomePlanet.showErrorDialog("The Home Planet Station could not put FTL's fullscreen setting back in its settings.ini:\n" + e.getMessage()); }
			}
		}
		rules.apply();
		if (!savesChanged) {
			try { victory.apply(); }
			catch (java.io.IOException e) { HomePlanet.showErrorDialog("The Home Planet Station could not record the choice after a final victory:\n" + e.getMessage()); }
		}
		HomePlanet.setDebugLogging(debugBox.isSelected());
		homeplanet.core.Music.enabled = musicBox.isSelected();
		homeplanet.core.Music.refresh(); // starts or stops right away
		java.awt.Window owner = getOwner();
		if (owner instanceof MainFrame) ((MainFrame) owner).cargoBay.updateSupplyButtons(); // the sell buttons follow the rule at once
		if (HomePlanet.saveConfig() && gameChanged) {
			JOptionPane.showMessageDialog(this, "The Home Planet Station will use the new FTL game folder the next time it starts.",
					"Settings", JOptionPane.INFORMATION_MESSAGE);
		}
		dispose();
	}

	/** The station's own blueprints: tick the starter ships (they can be commissioned), and Edit a blueprint's name and loadout. */
	private void starterShips() {
		final java.util.List<homeplanet.parser.CompanionMod.Remodel> all = homeplanet.parser.CompanionMod.load();
		if (all.isEmpty()) {
			JOptionPane.showMessageDialog(this, "No ship has been remodeled yet: there are no blueprints of your own.", "Blueprints", JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		JPanel list = new JPanel(new java.awt.GridBagLayout());
		java.awt.GridBagConstraints g = new java.awt.GridBagConstraints();
		g.anchor = java.awt.GridBagConstraints.WEST;
		g.insets = new Insets(2, 0, 2, 8);
		final java.util.List<JCheckBox> boxes = new java.util.ArrayList<JCheckBox>();
		final java.util.Set<homeplanet.parser.CompanionMod.Remodel> edited = new java.util.HashSet<homeplanet.parser.CompanionMod.Remodel>();
		for (int i = 0; i < all.size(); i++) {
			final homeplanet.parser.CompanionMod.Remodel r = all.get(i);
			final JCheckBox b = new JCheckBox(blueprintLabel(r), r.starter);
			b.setToolTipText("Ticked: a starter ship, available to commission");
			boxes.add(b);
			JButton edit = new JButton("Edit...");
			edit.setToolTipText(Words.Her() + " class, default name, and what a newly commissioned ship starts with");
			edit.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent e) {
					homeplanet.parser.CompanionMod.Loadout start = r.loadout != null ? homeplanet.parser.CompanionMod.copy(r.loadout)
							: homeplanet.parser.CompanionMod.loadoutOf(r.id);
					BlueprintDialog.Result res = BlueprintDialog.open(SettingsDialog.this, "Blueprint: " + r.id, null, start, null, r.id, false, r.starter, "OK");
					if (res == null) return;
					r.loadout = res.loadout;
					edited.add(r);
					b.setText(blueprintLabel(r));
				}
			});
			g.gridy = i; g.gridx = 0; g.weightx = 1;
			list.add(b, g);
			g.gridx = 1; g.weightx = 0;
			list.add(edit, g);
		}
		JPanel panel = new JPanel(new BorderLayout(0, 8));
		panel.add(new JLabel("<html>Ticked blueprints are starter ships: they can be commissioned at the Space Dock.<br>Edit sets a blueprint's class, default name and starting loadout.</html>"), BorderLayout.NORTH);
		javax.swing.JScrollPane sp = new javax.swing.JScrollPane(list);
		sp.setPreferredSize(new java.awt.Dimension(560, Math.min(340, 34 * all.size() + 12)));
		panel.add(sp, BorderLayout.CENTER);
		int r = JOptionPane.showConfirmDialog(this, panel, "Blueprints", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
		if (r != JOptionPane.OK_OPTION) return;
		java.util.List<String> changed = new java.util.ArrayList<String>();
		for (int i = 0; i < all.size(); i++) {
			boolean v = boxes.get(i).isSelected();
			if (v != all.get(i).starter) changed.add(all.get(i).id + ": " + (v ? "starter ship" : "not a starter ship"));
			all.get(i).starter = v;
			if (edited.contains(all.get(i))) changed.add(all.get(i).id + ": class, name and loadout edited");
		}
		if (changed.isEmpty()) return;
		try {
			homeplanet.parser.CompanionMod.save(all);
		} catch (Exception ex) {
			HomePlanet.showErrorDialog("The Home Planet Station could not update the blueprint list:\n" + ex);
			return;
		}
		homeplanet.parser.CompanionMod.register(all); // Commission sees the changes at once
		if (!edited.isEmpty()) homeplanet.core.Slipstream.writeMod(); // keep the mod's copy in step
		homeplanet.core.StationLog.entry("BLUEPRINTS", changed.size() + " change(s)", changed, homeplanet.core.Event.of("BLUEPRINTS").put("changes", changed.size()).details(changed));
	}
	private static String blueprintLabel(homeplanet.parser.CompanionMod.Remodel r) {
		String own = r.loadout != null && r.loadout.className.length() > 0 ? r.loadout.className : null;
		net.blerf.ftl.xml.ShipBlueprint bp = net.blerf.ftl.parser.DataManager.get().getShip(r.id);
		String cls = own != null ? own : bp != null ? CommissionDialog.classOf(bp) + " " + homeplanet.parser.CompanionMod.numberOf(r.id) : r.id;
		String text = cls + "  (" + r.ship + "'s layout, " + r.made + ")";
		if (!homeplanet.parser.CompanionMod.inGameData(r.id)) text += "  - not patched in yet";
		return text;
	}

	private void refreshLabels() {
		savesLabel.setText(saves.getPath());
		savesLabel.setToolTipText(saves.getPath());
		gameLabel.setText(game.getPath());
		gameLabel.setToolTipText(game.getPath() + " (where FTLGame.exe and ftl.dat are)");
		String slip = HomePlanet.config.getProperty(homeplanet.core.Slipstream.CFG_DIR);
		slipLabel.setText(slip == null || slip.isEmpty() ? "(not set: Change... finds Slipstream, or downloads it)" : slip);
		slipLabel.setToolTipText(slip == null ? "Slipstream carries the station's mod to FTL" : slip);
		pack();
	}

	/** A button that opens one of the fleet's places (a folder in the fleet in use when it's clicked), made first if it isn't there yet (an empty folder says more than an error). */
	private JButton placeButton(String label, String tip, final String place) {
		JButton b = new JButton(label);
		b.setToolTipText(tip);
		b.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) { File dir = new File(homeplanet.vault.Vault.get().root, place); dir.mkdirs(); openFolder(dir); }
		});
		return b;
	}
	private void openFolder(File dir) {
		try {
			homeplanet.core.Links.open(dir);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "The Home Planet Station could not open the folder:\n" + dir.getPath(),
					"Open folder", JOptionPane.WARNING_MESSAGE);
		}
	}

	/** A label and its choice on one line, the choice at its own width. */
	private static JPanel labelled(String name, javax.swing.JComponent choice) {
		JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		row.add(new JLabel(name));
		row.add(choice);
		return row;
	}

	private static JPanel folderRow(String name, JLabel path, ActionListener change) {
		JPanel row = new JPanel(new BorderLayout(8, 0));
		JLabel n = new JLabel(name);
		n.setPreferredSize(new java.awt.Dimension(132, n.getPreferredSize().height)); // "Slipstream folder:" fits (5.70)
		JButton b = new JButton("Change...");
		b.addActionListener(change);
		row.add(n, BorderLayout.WEST);
		row.add(path, BorderLayout.CENTER);
		row.add(b, BorderLayout.EAST);
		return row;
	}

	/** Shows a text file bundled in the jar (CREDITS.md, LICENSE) in a window of its own. */
	static final String LORE = "~ Incoming transmission from The Federation Home Planet ~\n\n"
			+ "Despite the ongoing war with the rebellion, the Federation has restored its long-range trade and communication network, "
			+ "carried by official stores and stations across the sectors.\n\n"
			+ "From the Home Planet, the Federation can once more reach beacons in many star systems: moving goods and crew between ships "
			+ "almost instantly, refitting hulls in its shipyards, and commissioning new ships wherever a captain needs one.\n\n"
			+ "Welcome home, Captain, and godspeed.";

	private void showLore() {
		javax.swing.JTextArea ta = new javax.swing.JTextArea(LORE, 11, 52);
		ta.setEditable(false);
		ta.setLineWrap(true);
		ta.setWrapStyleWord(true);
		ta.setOpaque(false);
		ta.setFont(MenuTheme.TEXT_FONT);
		JOptionPane.showMessageDialog(this, ta, "Lore", JOptionPane.PLAIN_MESSAGE);
	}

	private void showBundledText(String name, String title) {
		String text;
		try {
			java.io.InputStream in = getClass().getResourceAsStream("/" + name);
			if (in == null) throw new java.io.IOException("not bundled");
			text = new String(homeplanet.core.SafeFiles.readAll(in), "UTF-8");
			if (name.endsWith(".md")) text = text.replaceAll("(?<!\n)\n(?![\n*|#-])", " "); // the file is wrapped by hand; let the window wrap it
		} catch (Exception ex) {
			text = name + " couldn't be read from this build. It's in the source download, on the project's page.";
		}
		javax.swing.JTextArea ta = new javax.swing.JTextArea(text, 32, 92);
		ta.setEditable(false);
		ta.setLineWrap(true);
		ta.setWrapStyleWord(true);
		ta.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
		ta.setCaretPosition(0);
		javax.swing.JScrollPane sp = new javax.swing.JScrollPane(ta);
		JOptionPane.showMessageDialog(this, sp, title, JOptionPane.PLAIN_MESSAGE);
	}

	/** The fleet in use's choice after a final victory (entering or leaving Immersive Mode here switches fleets). */
	private void refreshVictory() {
		victory.refresh();
		homeplanet.parser.CareerRules career = homeplanet.parser.FinalVictory.fixed() != null ? homeplanet.parser.CareerRules.current() : null;
		homeplanet.vault.Vault v = homeplanet.vault.Vault.get();
		victoryHeading.setText("After a final victory" + (career != null ? " (" + homeplanet.vault.Vault.title(v.slot) + ": set by its difficulty)"
				: v.immersive ? " (" + homeplanet.vault.Vault.title(v.slot) + ")" : ""));
	}

	private static JPanel page() {
		JPanel p = new JPanel(new GridBagLayout());
		p.setBorder(BorderFactory.createEmptyBorder(10, 12, 6, 12));
		return p;
	}
	private static GridBagConstraints constraints() {
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.gridy = 0;
		c.anchor = GridBagConstraints.WEST;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(2, 0, 2, 0);
		c.weightx = 1;
		return c;
	}
	/**
	 * Check for Updates: main's version on GitHub against this one. Newer: in a git checkout, fetch it with GitHub
	 * Desktop; otherwise Update Now puts the new files in place, and the station closes for the Construction Yard to
	 * rebuild and reopen it.
	 */
	private void checkForUpdates() {
		String title = "Check for Updates";
		String latest;
		setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
		try {
			latest = homeplanet.core.Updater.latest();
		} catch (Exception e) {
			JOptionPane.showMessageDialog(this, "The Home Planet Station could not reach The Federation Home Planet:\n" + e.getMessage()
					+ "\n\nCheck the connection and try again. The address it asked: " + homeplanet.core.Updater.POM_URL, title, JOptionPane.WARNING_MESSAGE);
			return;
		} finally {
			setCursor(null);
		}
		String mine = HomePlanet.APP_VERSION;
		if (homeplanet.core.Updater.compare(latest, mine) <= 0) {
			JOptionPane.showMessageDialog(this, "The Home Planet Station is up to date: " + mine + " (the latest is " + latest + ").", title, JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		java.io.File root = homeplanet.core.Updater.installRoot();
		String news = "The Federation Home Planet has newer construction plans: " + latest + " (this station is " + mine + ").";
		if (root == null) {
			JOptionPane.showMessageDialog(this, news + "\n\nThis copy wasn't built by the Construction Yard, so it can't update itself.\nDownload the new version from "
					+ homeplanet.core.Updater.PAGE_URL, title, JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		if (homeplanet.core.Updater.isGitCheckout(root)) {
			JOptionPane.showMessageDialog(this, news + "\n\nThis station's folder is a git checkout: fetch the new version (GitHub Desktop: Fetch, then Pull),\n"
					+ "then run the Construction Yard.", title, JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		Object[] opts = {"Update Now", "Later"};
		if (JOptionPane.showOptionDialog(this, news + "\n\nUpdate Now downloads them and rebuilds the station: it closes, the Construction Yard builds the new version, "
				+ "then opens it again.\nYour fleets, settings, mods and the downloaded JDK and Maven aren't touched.", title,
				JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]) != 0) return;
		final java.awt.Window owner = getOwner();
		if (owner instanceof MainFrame && !((MainFrame) owner).mayClose("update the station")) return;
		homeplanet.core.Updater.Result r;
		setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
		try {
			java.io.File zip = homeplanet.core.Updater.download(root);
			r = homeplanet.core.Updater.apply(root, zip);
			zip.delete();
		} catch (Exception e) {
			HomePlanet.showErrorDialog("The Home Planet Station could not take on the new construction plans. Nothing was changed:\n" + e.getMessage());
			return;
		} finally {
			setCursor(null);
		}
		try {
			homeplanet.core.Updater.startRebuild(root);
		} catch (Exception e) {
			HomePlanet.showErrorDialog("The new construction plans (" + r.version + ") are in place, but the Construction Yard could not be started:\n" + e.getMessage()
					+ "\n\nClose the station and run \"" + homeplanet.core.Updater.buildScript() + "\" in " + root + ".");
			return;
		}
		dispose();
		if (owner instanceof MainFrame) ((MainFrame) owner).closeNow();
		else System.exit(0);
	}

	static void heading(JPanel body, GridBagConstraints c, String text) {
		JLabel h = new JLabel(text);
		h.setFont(MenuTheme.HEADING_FONT);
		h.setForeground(MenuTheme.GOLD);
		if (c.gridy > 0) h.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
		body.add(h, next(c));
	}

	private static GridBagConstraints next(GridBagConstraints c) {
		GridBagConstraints copy = (GridBagConstraints) c.clone();
		c.gridy++;
		return copy;
	}

	/** The blocked commanders, to unblock one at a time (at once: it isn't one of the settings Save waits for). */
	private void unblock() {
		while (true) {
			java.util.List<homeplanet.comm.Blocks.Entry> l = homeplanet.comm.Blocks.list();
			if (l.isEmpty()) return;
			String[] names = new String[l.size()];
			for (int i = 0; i < names.length; i++) {
				homeplanet.comm.Blocks.Entry e = l.get(i);
				names[i] = (e.name.isEmpty() ? "A commander" : e.name) + "  (station " + e.station + (e.address.isEmpty() ? "" : ", " + e.address) + ")";
			}
			javax.swing.JList<String> list = new javax.swing.JList<String>(names);
			list.setSelectedIndex(0);
			list.setVisibleRowCount(Math.min(8, names.length));
			JPanel p = new JPanel(new java.awt.BorderLayout(0, 8));
			p.add(new JLabel("Their hails go unanswered, and your station doesn't answer their searches."), java.awt.BorderLayout.NORTH);
			p.add(new javax.swing.JScrollPane(list), java.awt.BorderLayout.CENTER);
			Object[] opts = {"Unblock", "Close"};
			int r = javax.swing.JOptionPane.showOptionDialog(this, p, "Blocked commanders", javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE, null, opts, opts[1]);
			if (r != 0 || list.getSelectedIndex() < 0) return;
			homeplanet.comm.Blocks.unblock(l.get(list.getSelectedIndex()).station);
		}
	}

}
