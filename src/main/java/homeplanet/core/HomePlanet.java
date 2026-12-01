package homeplanet.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import javax.imageio.ImageIO;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileFilter;

import net.blerf.ftl.parser.DataManager;
import net.blerf.ftl.parser.DefaultDataManager;
import net.blerf.ftl.parser.SavedGameParser;
import net.vhati.modmanager.core.FTLUtilities;

import homeplanet.parser.CompanionMod;
import homeplanet.parser.Retrofit;
import homeplanet.ui.MainFrame;
import homeplanet.vault.Vault;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Federation Home Planet: a space station for FTL: Faster Than Light, where a captain keeps a fleet of ships and
 * boards whichever one the next journey calls for. This class is the program's entry point: it reads the config,
 * finds FTL's data and saves, opens the vault, loads the game data, and shows the station.
 *
 * Federation Home Planet grew out of FTL Homeworld by ManApart (iceburg333); see CREDITS.md.
 */
public class HomePlanet {
	private static final Logger log = LoggerFactory.getLogger(HomePlanet.class);

	public static final String APP_NAME = "Federation Home Planet";
	public static final String APP_VERSION = "7.20";
	public static String version() { return APP_VERSION; }

	/** FTL's saves folder (continue.sav lives here; the vault is a folder inside it). */
	public static File save_location = null;
	/** FTL's data folder (ftl.dat). */
	public static File datsPath = null;
	public static SavedGameParser savedGameParser;

	// ---- settings (all kept in the cfg) ----
	public static boolean launchThroughSteam = false;
	/**
	 * FTL started with its -directx switch (heromedel, 5.64): Direct3D instead of OpenGL, Windows only. In a window (docked
	 * included) FTL's loading took 88 s with OpenGL on heromedel's PC, a few with Direct3D.
	 */
	public static boolean launchDirectX = false;
	/** Ships can only trade in the Cargo Bay while docked at a station (a beacon with a store). */
	public static boolean storeRequirement = false;
	/** A New Journey can only begin while the boarded ship is docked at a station. */
	public static boolean journeyStoreRequirement = false;
	/** Scrapping a ship may strip her (optional) systems into the Cargo Bay, at a fee each (see Economy.stripFee). */
	public static boolean stripAllowed = false;
	/** Sandbox Mode: what taking a system off at Refit costs (Economy.NOT_ALLOWED, 0, 25 or 50); Immersive Mode's is the career's. */
	public static int removalFee = 0;
	/** Sandbox Mode: what a New Journey costs (0, 200, 500 or 1000); Immersive Mode's is the career's. */
	public static int journeyFee = 0;
	/** House rule: missiles and drone parts can be sold at half the store price (FTL's own stores don't buy them). */
	public static boolean sellSupplies = false;
	/** Commission: only ship layouts the FTL profile has unlocked; and (nested) custom ships only if their base layout is unlocked. */
	public static boolean commissionUnlockedOnly = false, commissionCustomUnlockedOnly = false;
	/** HR1: stored systems can be sold, for half their price and half the upgrades paid for. */
	public static boolean sellSystems = false;
	/** Sandbox Mode: an augment thrown away for want of room is shipped home by her crew (Economy.augmentsHome). */
	public static boolean augmentsHome = true;
	/** HR2: commissioning a ship costs scrap from the storage hold, at this percent of her price (50, 75 or 100). */
	public static boolean commissionCosts = false;
	public static int commissionPercent = 100;
	/** Hidden (the cfg only, never Settings): which expeditions the Space Dock offers. 2 the crew expeditions (heromedel's system, 5.00; the default), 0 hiring alone (1, the old board of jobs, went at 5.67 and reads as 2). */
	public static int expeditionType = 2;
	/** With HR2: the free ship an empty shipyard (no ship docked, boarded or in the Junkyard) offers: "kestrel", "any" or "relief". */
	public static String freeShip = "relief";
	/** With HR2: each ship layout unlocked in the FTL profile after this was turned on can be commissioned free, once. */
	public static boolean unlockFreeShips = false;
	/**
	 * Immersive Mode: an Immersive career's fleet is in use; its rules are fixed (the methods below, and {@link Economy}
	 * for fees and prices); restoring and recovering are off.
	 */
	public static boolean immersiveMode = false;
	/** Transmissions from The Federation Home Planet (the inbox on the Space Dock). Immersive Mode turns it on. */
	public static boolean immersiveNotifications = false;
	/** Immersive Mode: whole ships may change hands over Long Range Comm. (with another Immersive fleet that allows it too). */
	public static boolean immersiveShipTrading = false;
	/** Long Range Comm.: an Immersive career may trade with one of another difficulty (when the other allows it too). */
	public static boolean immersiveAnyLevel = true;
	/** Long Range Comm.: a priority message from another commander pops up (off: it goes to the inbox, marked priority). */
	public static boolean longRangePopups = true;
	/** Sandbox Mode's Career messages (with Immersive Notifications): the welcome, promotions, achievement rewards, the stipend. */
	public static boolean careerMessages = false;
	/** Is a career running in the fleet in use: always in Immersive Mode, and in Sandbox Mode with Career messages on. */
	public static boolean career() { return immersiveMode || (immersiveNotifications && careerMessages); } // (the Sandbox setting: Immersive Mode always has a career)
	/** Sandbox Mode's Reputation rule: the fleet earns and loses reputation for its ships' service (homeplanet.vault.Reputation). */
	public static boolean reputationOn = false;
	/** Does the fleet in use earn and lose reputation: always in Immersive Mode, and in Sandbox Mode with its Reputation rule. */
	public static boolean reputation() { return immersiveMode || reputationOn; }
	/**
	 * How Reputation Can be Used (heromedel, 5.15; any mode, never locked): 1 New Journeys and Pleads, 2 Vanilla-Breaking
	 * Actions (and 1), 3 Only as a score. Wherever it can't be used, scrap pays. Default 1.
	 */
	public static int reputationUse = 1;
	/**
	 * The infirmary (heromedel, 6.61): on an expedition a crewmate's outstanding success can save a life, and the badly
	 * hurt are laid up for a while, a level lost. The fleet in use's: Sandbox Mode's in its rules (off unless chosen), an
	 * Immersive career's in its career file (on unless chosen, and never locked).
	 */
	public static boolean infirmary = false;
	/** Sandbox Mode's reputation rate (heromedel, 6.13): 0 x1, 1 x1.5, 2 x2; changeable in Settings. A career's is its difficulty's (vault.Reputation.rateLevel). */
	public static int reputationRate = 0;
	/** The normal fleet's choice after a final victory: nothing, rescue (Choice) or museum; reward before 6.47 (see parser.FinalVictory; the Immersive fleet's is in its career). */
	public static String finalVictory = "nothing";
	/** The museum's reward after a final victory (6.47, heromedel): full, half or none of her value; full as before. */
	public static String finalVictoryPay = "full";
	/** Rescued Ships after Victory moved to Hard difficulty (heromedel, 6.02): kept without asking, on Hard. Locked on in a Hard career (see parser.FinalVictory.toHard). */
	public static boolean rescuedToHard = false;
	// ---- the rules in force: Sandbox Mode's own (the fields above, as Settings has them), or an Immersive career's, fixed ----
	// Immersive Mode never writes over the fields: each rule is read through its method, which answers for the mode in use.

	public static boolean storeRequirement() { return immersiveMode || storeRequirement; }
	public static boolean journeyStoreRequirement() { return immersiveMode || journeyStoreRequirement; }
	public static boolean commissionCosts() {
		if (!immersiveMode) return commissionCosts;
		homeplanet.parser.CareerRules r = homeplanet.parser.CareerRules.current();
		return r == null || !r.commissionFree(); // a Custom career may make it free, as Sandbox Mode can (6.48)
	}
	public static boolean sellSupplies() { return immersiveMode || sellSupplies; }
	public static boolean sellSystems() { return immersiveMode || sellSystems; }
	public static boolean unlockFreeShips() { return immersiveMode || unlockFreeShips; }
	public static boolean immersiveNotifications() { return immersiveMode || immersiveNotifications; }
	public static boolean commissionUnlockedOnly() { return immersiveMode || commissionUnlockedOnly; }
	public static boolean commissionCustomUnlockedOnly() { return immersiveMode || commissionCustomUnlockedOnly; }
	/** Immersive Mode is off: the player's own rules are in force again (they were never changed). */
	public static void leaveImmersive() { immersiveMode = false; }
	public static boolean debugLogging = false;

	/** The settings file: beside the program, or in the folder a second station was started with (--station). */
	public static File propFile = new File(appDir(), "federation-home-planet.cfg");
	/** A second station on this computer (for trying Long Range Comm. alone): its own settings and saves folder. */
	public static boolean secondStation = false;
	public static final Properties config = new Properties();

	/**
	 * True once the companion mod, as last built, was patched in this session. The game data was read before that
	 * patch, so the in-game check would still think the mod is missing until a restart.
	 */

	/** The arguments the station was started with, but --restarted: Restart starts the new one with the same (a second station stays one). */
	public static final java.util.List<String> startArgs = new java.util.ArrayList<String>();
	/** Started by Restart (5.79): the station that started it may still hold the saves folder a moment. */
	private static boolean restarted = false;

	public static void main(String[] args) {
		// Linux (7.18): Java starts a program through a helper of its own, which can die under Steam (its overlay is slipped
		// into everything a game starts): "Failed to exec spawn helper". Started directly, as Java's FORK way does, it can't.
		// Before anything is started, since Java reads it once.
		if (System.getProperty("os.name", "").equals("Linux") && System.getProperty("jdk.lang.Process.launchMechanism") == null)
			System.setProperty("jdk.lang.Process.launchMechanism", "FORK");
		for (String s : args) { if (s.equals("--restarted")) restarted = true; else startArgs.add(s); }
		for (int i = 0; i + 1 < args.length; i++) {
			if (!args[i].equals("--station")) continue;
			File dir = new File(args[i + 1]).getAbsoluteFile();
			dir.mkdirs();
			propFile = new File(dir, "federation-home-planet.cfg");
			secondStation = true;
		}
		homeplanet.ui.MenuTheme.install(); // pop-up windows in the station's dark blue
		homeplanet.ui.EscClose.install(); // Esc as the close box, in every window but the station's own (6.20)
		homeplanet.ui.Tips.install(); // tooltips off the mouse and off their button, there while it's pointed at (6.57)
		ImageIO.setUseCache(false); // small images don't need disk buffering
		savedGameParser = new SavedGameParser();
		boolean writeConfig = loadConfig();
		startFileLog();
		log.info("{} {} on Java {} ({} {}), in {}", APP_NAME, APP_VERSION, System.getProperty("java.version"), System.getProperty("os.name"), System.getProperty("os.arch"), appDir());
		Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
			public void uncaughtException(Thread t, Throwable e) { log.error("Uncaught in " + t.getName(), e); }
		});

		// FTL's saves folder first (6.55, heromedel): the station's settings are kept in it, so a new release folder finds
		// them all (FTL's folder and Slipstream's with them) and asks nothing it was told before
		save_location = savesFolder();
		if (save_location == null) {
			showErrorDialog("The Home Planet Station could not find FTL's saves folder.\n\nFTL makes it the first time it runs: if FTL hasn't been played on this computer yet, start it once, wait for its main menu, quit it, "
					+ "then start The Home Planet Station again.\n\nThe Inter-Station Services cannot function without it, so The Home Planet Station will now close."); // heromedel, 6.62: say why, and what to do
			System.exit(1);
		}
		if (!(restarted ? StationLock.claimWaiting(save_location, 10000) : StationLock.claim(save_location))) { // another copy is open on these saves (5.45)
			final String says = StationLock.inUseMessage(save_location);
			onEdt(new java.util.concurrent.Callable<Void>() { public Void call() {
				JOptionPane.showMessageDialog(null, says, "Already open", JOptionPane.WARNING_MESSAGE);
				return null;
			} });
			System.exit(0);
		}
		writeConfig |= !save_location.getAbsolutePath().equals(config.getProperty("ftlSavePath"));
		writeConfig |= !loadSavesSettings(); // none there yet: a first start, or a cfg from before 6.55 carried over
		applySettings();

		// FTL's data: the folder kept, else the one found and confirmed, else the one chosen
		datsPath = gameFolder();
		if (datsPath == null) {
			showErrorDialog("FTL's files were not found. The Home Planet Station can't open without them.\nIt will now close.");
			System.exit(1);
		}
		writeConfig |= !datsPath.getAbsolutePath().equals(config.getProperty("ftlDatsPath"));
		// First setup, asked once: Steam launching (for the Steam version), then the House Rules window while any rule was never set.
		// A rule missing from the config starts ticked, except the selling and pricing house rules; rules already set keep their value.
		if (config.getProperty("launch_through_steam") == null && datsPath.getAbsolutePath().toLowerCase().contains("steamapps")) {
			launchThroughSteam = confirm("This looks like the Steam version of FTL.\nLaunch FTL through Steam?", "Launch through Steam");
			onEdt(new java.util.concurrent.Callable<Void>() { public Void call() {
				JOptionPane.showMessageDialog(null, "One more thing for the Steam version: turn off Steam Cloud for FTL.\n\n"
						+ "In your Steam library, right-click FTL, then Properties, General, and untick keeping saves in the Steam Cloud.\n\n"
						+ "With it on, Steam can bring back a ship you docked as a second copy, or restore an old FTL profile.", "Steam Cloud", JOptionPane.WARNING_MESSAGE);
				return null;
			} });
			config.setProperty("launch_through_steam", Boolean.toString(launchThroughSteam));
			writeConfig = true;
		}
		boolean rulesMissing = false, chooseMode = false;
		int missing = 0;
		for (String key : RULE_KEYS) if (config.getProperty(key) == null) { rulesMissing = true; missing++; }
		if (rulesMissing) {
			storeRequirement = flag("store_requirement", true);
			journeyStoreRequirement = flag("new_journey_store_requirement", true);
			stripAllowed = flag("strip_when_scrapping", true);
			sellSupplies = flag("sell_supplies", false);
			commissionUnlockedOnly = flag("commission_unlocked_only", true);
			commissionCustomUnlockedOnly = flag("commission_custom_unlocked_only", true);
				// a first startup chooses its mode (once the folders and the fleet exist, so Immersive Mode can be entered, below);
			// an older station missing only a newer rule just sees the rules again
			if (missing == RULE_KEYS.length) chooseMode = true;
			else onEdt(new java.util.concurrent.Callable<Void>() { public Void call() { homeplanet.ui.HouseRulesDialog.ask(); return null; } });
			writeConfig = true; // saveConfig writes every rule, so this is asked once
		}
		if (writeConfig) saveConfig();

		// the words folder beside the program, and its check: a copy's broken entry is named in the debug log, and the station's own words stand (5.89)
		Lore.prepare();
		Lore.check();
		homeplanet.parser.Transmissions.loreCheck(); // the letters and the expedition words, read by their own readers (5.991)
		homeplanet.parser.Expeditions.loreCheck();

		// The vault (files only so far; the ships are read once the game data is in)
		try {
			Vault.open(save_location, immersiveMode); // Immersive Mode has a fleet of its own
		} catch (IOException e) {
			log.error("Could not open the vault in " + save_location, e);
			showErrorDialog("The Home Planet Station could not open its fleet records in:\n" + save_location + "\n\n" + e);
			System.exit(1);
		}
		startRest(chooseMode);
	}

	/** The settings as the cfg has them, into the fields (the rules in force, the launch, the music). */
	private static void applySettings() {
		setDebugLogging(Boolean.parseBoolean(config.getProperty("debug_logging", "false")) || Boolean.getBoolean("homeplanet.debug"));
		launchThroughSteam = flag("launch_through_steam");
		launchDirectX = flag("launch_directx");
		storeRequirement = flag("store_requirement");
		journeyStoreRequirement = flag("new_journey_store_requirement");
		stripAllowed = flag("strip_when_scrapping");
		removalFee = Economy.removalFee(config.getProperty("refit_removal_fee"));
		journeyFee = Economy.journeyFee(config.getProperty("new_journey_fee"));
		sellSupplies = flag("sell_supplies");
		commissionUnlockedOnly = flag("commission_unlocked_only");
		commissionCustomUnlockedOnly = flag("commission_custom_unlocked_only");
		sellSystems = flag("sell_systems");
		augmentsHome = flag("augments_home", true);
		commissionCosts = flag("commission_costs_scrap");
		commissionPercent = percent(config.getProperty("commission_price_percent"));
		expeditionType = "0".equals(config.getProperty("expedition_type", "2").trim()) ? 0 : 2; // 0 is hiring alone, anything else the crew expeditions
		freeShip = homeplanet.parser.FreeCommand.norm(config.getProperty("free_ship", "relief")); // the relief ship unless chosen otherwise
		unlockFreeShips = flag("unlock_free_ships");
		immersiveMode = flag("immersive_mode");
		Vault.immersiveSlot = Vault.slotOf(config.getProperty("immersive_slot")); // which Immersive career
		immersiveNotifications = flag("immersive_notifications");
		immersiveShipTrading = flag("immersive_ship_trading");
		immersiveAnyLevel = flag("immersive_any_level", true);
		longRangePopups = flag("long_range_popups", true);
		careerMessages = flag("career_messages");
		infirmary = flag("infirmary"); // Sandbox Mode's; an Immersive career's comes in with its fleet (fleetOpened)
		reputationOn = flag("reputation");
		try { reputationUse = Math.max(1, Math.min(3, Integer.parseInt(config.getProperty("reputation_use", "1").trim()))); } catch (NumberFormatException e) { reputationUse = 1; }
		try { reputationRate = Math.max(0, Math.min(2, Integer.parseInt(config.getProperty("reputation_rate", "0").trim()))); } catch (NumberFormatException e) { reputationRate = 0; }
		try { homeplanet.parser.PlayerRank.setting = Math.max(0, Math.min(2, Integer.parseInt(config.getProperty(homeplanet.parser.PlayerRank.CFG, "0").trim()))); } catch (NumberFormatException e) { homeplanet.parser.PlayerRank.setting = 0; }
		finalVictory = config.getProperty("final_victory", "nothing");
		finalVictoryPay = config.getProperty("final_victory_pay", "full");
		rescuedToHard = Boolean.parseBoolean(config.getProperty("rescued_to_hard", "false"));
		Music.enabled = Boolean.parseBoolean(config.getProperty("title_music", "true"));
	}

	/** The rest of the startup, once the settings, the folders and the fleet are in: Slipstream, FTL's data, the fleet's stock, the window. */
	private static void startRest(final boolean chooseMode) {
		// Slipstream, offered once before anything needs it (after the vault opens, so its log entry goes there).
		// On the event thread: a file chooser opened from this thread comes up empty on Windows, and every later one with it.
		final boolean[] offered = {false};
		try {
			javax.swing.SwingUtilities.invokeAndWait(new Runnable() {
				public void run() { offered[0] = Slipstream.offerAtStart(); }
			});
		} catch (Exception e) {
			log.warn("Could not offer Slipstream", e);
		}
		if (offered[0]) saveConfig();

		// The game data, plus our own blueprints (retrofit copies, remodels, designs) so their ships can be read
		try {
			DefaultDataManager dataManager = new DefaultDataManager(datsPath);
			DataManager.setInstance(dataManager);
			dataManager.setDLCEnabledByDefault(true);
			CompanionMod.register(CompanionMod.load());
		} catch (Exception e) {
			log.error("Error parsing FTL resources in " + datsPath, e);
			showErrorDialog("The Home Planet Station could not read FTL's files in:\n" + datsPath + "\n\n" + e);
			System.exit(1);
		}

		try {
			Vault.get().takeStock();
			Vault.get().storage();
		} catch (IOException e) {
			log.error("Could not take stock of the vault", e);
			showErrorDialog("The Home Planet Station could not take stock of the fleet:\n" + e);
		}
		// First setup: Sandbox Mode or Immersive Mode, then the rules the chosen mode leaves to the player
		if (chooseMode) {
			onEdt(new java.util.concurrent.Callable<Void>() { public Void call() { homeplanet.ui.ModeChoiceDialog.ask(); return null; } });
			saveConfig();
		}

		javax.swing.SwingUtilities.invokeLater(new Runnable() {
			public void run() {
				try {
					// a click outside an open dropdown list only closes it; it doesn't also press whatever is underneath
					javax.swing.UIManager.put("PopupMenu.consumeEventOnClose", Boolean.TRUE);
					MainFrame frame = new MainFrame(APP_NAME, APP_VERSION);
					frame.setVisible(true);
					Music.refresh();
					SaveWatcher.start(); // FTL's writes to continue.sav, for final victories
					GameGuard.warm(); // the first Board or Dock answers as fast as the rest
				} catch (Exception e) {
					log.error("Exception while creating the main window.", e);
					showErrorDialog("Communication with The Home Planet Station could not be opened:\n" + e);
					System.exit(1);
				}
			}
		});
	}

	// ---- config ----

	private static boolean flag(String key) { return flag(key, false); }
	/** A price multiplier from the cfg: 50, 75 or 100 (anything else is 100). */
	private static int percent(String v) {
		try { int p = Integer.parseInt(v == null ? "" : v.trim()); if (p == 50 || p == 75) return p; } catch (NumberFormatException e) { }
		return 100;
	}
	private static boolean flag(String key, boolean dflt) { return Boolean.parseBoolean(config.getProperty(key, Boolean.toString(dflt))); }

	/** The rules the first-run House Rules window sets. */
	private static final String[] RULE_KEYS = {"store_requirement", "new_journey_store_requirement", "strip_when_scrapping", "sell_supplies",
			"commission_unlocked_only", "commission_custom_unlocked_only"};

	/** Reads the config beside the program. Returns true if it should be written (there is none yet). */
	private static boolean loadConfig() {
		if (!propFile.isFile()) return true;
		InputStream in = null;
		try {
			in = new FileInputStream(propFile);
			config.load(in);
		} catch (IOException e) {
			showErrorDialog("The Home Planet Station could not read its settings from " + propFile.getPath());
			log.error("Could not read " + propFile, e);
		} finally {
			try { if (in != null) in.close(); } catch (IOException e) { }
		}
		return false;
	}

	/**
	 * Another saves folder is another fleet (its own ships, designs and remodels): the station claims it, opens its vault and
	 * takes stock, as at startup. The cfg line is written with the rest by {@link #saveConfig}.
	 */
	public static void changeSavesFolder(File saves) {
		save_location = saves;
		homeplanet.core.StationLock.claim(saves); // this station's now (looked at when chosen), the old folder let go
		try {
			Vault.open(saves, immersiveMode);
			CompanionMod.register(CompanionMod.load());
			Vault.get().takeStock();
		} catch (IOException e) {
			showErrorDialog("The Home Planet Station could not open its fleet records in:\n" + saves + "\n\n" + e);
		}
	}
	public static boolean saveConfig() {
		if (save_location != null) config.setProperty("ftlSavePath", save_location.getAbsolutePath());
		if (datsPath != null) config.setProperty("ftlDatsPath", datsPath.getAbsolutePath());
		config.setProperty("launch_through_steam", Boolean.toString(launchThroughSteam));
		config.setProperty("launch_directx", Boolean.toString(launchDirectX));
		config.setProperty("debug_logging", Boolean.toString(debugLogging));
		config.setProperty("store_requirement", Boolean.toString(storeRequirement));
		config.setProperty("new_journey_store_requirement", Boolean.toString(journeyStoreRequirement));
		config.setProperty("strip_when_scrapping", Boolean.toString(stripAllowed));
		config.setProperty("refit_removal_fee", Integer.toString(removalFee));
		config.setProperty("new_journey_fee", Integer.toString(journeyFee));
		config.setProperty("career_messages", Boolean.toString(careerMessages));
		config.setProperty("reputation", Boolean.toString(reputationOn));
		config.setProperty("reputation_rate", Integer.toString(reputationRate));
		config.setProperty(homeplanet.parser.PlayerRank.CFG, Integer.toString(homeplanet.parser.PlayerRank.setting));
		config.setProperty("sell_supplies", Boolean.toString(sellSupplies));
		config.setProperty("commission_unlocked_only", Boolean.toString(commissionUnlockedOnly));
		config.setProperty("commission_custom_unlocked_only", Boolean.toString(commissionCustomUnlockedOnly));
		config.setProperty("sell_systems", Boolean.toString(sellSystems));
		config.setProperty("augments_home", Boolean.toString(augmentsHome));
		config.setProperty("commission_costs_scrap", Boolean.toString(commissionCosts));
		config.setProperty("commission_price_percent", Integer.toString(commissionPercent));
		config.setProperty("expedition_type", Integer.toString(expeditionType));
		config.setProperty("free_ship", freeShip);
		config.setProperty("unlock_free_ships", Boolean.toString(unlockFreeShips));
		config.setProperty("immersive_mode", Boolean.toString(immersiveMode));
		config.setProperty("immersive_slot", Vault.immersiveSlot);
		config.setProperty("final_victory", finalVictory);
		config.setProperty("final_victory_pay", finalVictoryPay);
		config.setProperty("rescued_to_hard", Boolean.toString(rescuedToHard));
		config.setProperty("immersive_notifications", Boolean.toString(immersiveNotifications));
		config.setProperty("immersive_ship_trading", Boolean.toString(immersiveShipTrading));
		config.setProperty("immersive_any_level", Boolean.toString(immersiveAnyLevel));
		config.setProperty("long_range_popups", Boolean.toString(longRangePopups));
		config.setProperty("title_music", Boolean.toString(Music.enabled));
		// how reputation can be used is the fleet in use's (6.55): an Immersive career keeps its own, the cfg holds Sandbox Mode's
		if (!Vault.isOpen() || !Vault.get().immersive) config.setProperty("reputation_use", Integer.toString(reputationUse));
		else if (homeplanet.parser.Career.started(Vault.get().root)) {
			try { homeplanet.parser.Career.setReputationUse(Vault.get().root, reputationUse); }
			catch (IOException e) { log.warn("Could not keep how reputation can be used in {}: {}", Vault.get().root, e.toString()); }
		}
		// the infirmary, the same way (6.61)
		if (!Vault.isOpen() || !Vault.get().immersive) config.setProperty("infirmary", Boolean.toString(infirmary));
		else if (homeplanet.parser.Career.started(Vault.get().root)) {
			try { homeplanet.parser.Career.setInfirmary(Vault.get().root, infirmary); }
			catch (IOException e) { log.warn("Could not keep the infirmary's setting in {}: {}", Vault.get().root, e.toString()); }
		}
		// three files (6.55, heromedel): beside the program, where things are; in FTL's saves folder, the station's own
		// settings; in Sandbox Mode's fleet, its rules. Each whole on its own, so a failed write leaves the others as they were
		Properties here = new Properties(), station = new Properties(), sandbox = new Properties();
		for (String k : config.stringPropertyNames()) {
			String v = config.getProperty(k);
			if (PATH_KEYS.contains(k)) { here.setProperty(k, v); station.setProperty(k, v); } // the saves folder's copy finds FTL for a new release folder
			else if (SANDBOX_KEYS.contains(k)) sandbox.setProperty(k, v);
			else station.setProperty(k, v);
		}
		File stationFile = stationFile(), rulesFile = sandboxRulesFile();
		File failed = null;
		try {
			failed = propFile;
			ByteArrayOutputStream buf = new ByteArrayOutputStream();
			here.store(buf, APP_NAME + " - where things are (the station's settings are in FTL's saves folder: " + STATION_CFG + ")");
			SafeFiles.write(propFile, buf.toByteArray(), false);
			if (stationFile != null) {
				failed = stationFile;
				buf = new ByteArrayOutputStream();
				station.store(buf, APP_NAME + " - the station's settings, the same for every career (Sandbox Mode's rules are in " + Vault.FOLDER + "/rules.xml)");
				SafeFiles.write(stationFile, buf.toByteArray(), false);
			}
			if (rulesFile != null) {
				failed = rulesFile;
				Store.write(rulesFile, sandbox, "Sandbox Mode's rules: its House Rules and the rest Settings sets for it (an Immersive career's are in its own career.xml)");
			}
			return true;
		} catch (IOException e) {
			log.error("Error saving settings to " + failed.getPath(), e);
			showErrorDialog("The Home Planet Station could not save its settings to " + failed.getPath());
			return false;
		}
	}

	/** The station's settings file in FTL's saves folder (6.55): the same for every career, found again by a new release folder. */
	public static final String STATION_CFG = "federation-home-planet.cfg";
	/** Where things are: the only lines kept beside the program (6.55, heromedel). */
	static final java.util.List<String> PATH_KEYS = java.util.Arrays.asList("ftlDatsPath", "ftlSavePath", Slipstream.CFG_DIR);
	/** Sandbox Mode's own rules (its House Rules and the rest Settings sets for it): kept in its fleet's rules.xml (6.55). */
	static final java.util.List<String> SANDBOX_KEYS = java.util.Arrays.asList("store_requirement", "new_journey_store_requirement",
			"strip_when_scrapping", "refit_removal_fee", "new_journey_fee", "career_messages", "reputation", "reputation_use", "reputation_rate", "infirmary",
			homeplanet.parser.PlayerRank.CFG, "sell_supplies", "commission_unlocked_only", "commission_custom_unlocked_only", "sell_systems",
			"augments_home", "commission_costs_scrap", "commission_price_percent", "expedition_type", "free_ship", "unlock_free_ships",
			"final_victory", "final_victory_pay", "rescued_to_hard", "immersive_notifications",
			homeplanet.parser.CrewNames.CFG_LISTS, homeplanet.parser.CrewNames.CFG_HUMAN, homeplanet.parser.CrewNames.CFG_ENGI); // the crew's names, each fleet its own (6.62)
	/** The station's settings file, in FTL's saves folder (null until it's known). */
	public static File stationFile() { return save_location == null ? null : new File(save_location, STATION_CFG); }
	/** Sandbox Mode's rules, in its fleet's folder (null until the saves folder is known). */
	public static File sandboxRulesFile() { return save_location == null ? null : Store.file(Vault.rootOf(save_location, Vault.SANDBOX), "rules"); }

	/**
	 * Reads the settings kept in FTL's saves folder over the ones beside the program: the station's file, then Sandbox
	 * Mode's rules. A folder kept beside the program stays (this computer's), the rest is the saves folder's. False if
	 * there were none there (a first start, or a cfg from before 6.55, whose lines move there on the next save).
	 */
	private static boolean loadSavesSettings() {
		boolean any = false;
		File f = stationFile();
		if (f != null && f.isFile()) {
			Properties p = new Properties();
			InputStream in = null;
			try {
				in = new FileInputStream(f);
				p.load(in);
				any = true;
			} catch (IOException e) {
				log.error("Could not read " + f, e);
				showErrorDialog("The Home Planet Station could not read its settings from " + f.getPath());
			} finally {
				try { if (in != null) in.close(); } catch (IOException e) { }
			}
			for (String k : p.stringPropertyNames()) if (!PATH_KEYS.contains(k) || config.getProperty(k) == null) config.setProperty(k, p.getProperty(k));
		}
		File r = sandboxRulesFile();
		if (r != null && r.isFile()) {
			Properties p = Store.read(r);
			for (String k : p.stringPropertyNames()) config.setProperty(k, p.getProperty(k));
			any = true;
		}
		return any;
	}

	/** Sandbox Mode's way reputation can be used (the cfg's), 1 to 3. */
	public static int sandboxReputationUse() {
		try { return Math.max(1, Math.min(3, Integer.parseInt(config.getProperty("reputation_use", "1").trim()))); } catch (NumberFormatException e) { return 1; }
	}
	/** How reputation can be used in this fleet: an Immersive career's own (6.55), else Sandbox Mode's (a career from before 6.55 shared it). */
	public static int reputationUseOf(File fleetRoot, boolean immersive) {
		return immersive ? homeplanet.parser.Career.reputationUse(fleetRoot, sandboxReputationUse()) : sandboxReputationUse();
	}
	/** Sandbox Mode's infirmary (its rules'): off unless chosen. */
	public static boolean sandboxInfirmary() { return Boolean.parseBoolean(config.getProperty("infirmary", "false").trim()); }
	/** The infirmary in this fleet: an Immersive career's own (on unless chosen; 6.61), else Sandbox Mode's. */
	public static boolean infirmaryOf(File fleetRoot, boolean immersive) {
		return immersive ? homeplanet.parser.Career.infirmary(fleetRoot, true) : sandboxInfirmary();
	}
	/** A fleet has just been opened (at startup, or a switch of career): its own settings come into force. */
	public static void fleetOpened(Vault v) {
		reputationUse = reputationUseOf(v.root, v.immersive);
		infirmary = infirmaryOf(v.root, v.immersive);
	}

	// ---- dialogs ----

	/**
	 * Runs a dialog on the event thread and waits for its answer (directly, when already on it). Startup runs on the
	 * main thread, and Swing windows opened from there misbehave: a Windows file chooser comes up empty, and every
	 * later one with it.
	 */
	@SuppressWarnings("unchecked")
	static <T> T onEdt(final java.util.concurrent.Callable<T> c) {
		try {
			if (javax.swing.SwingUtilities.isEventDispatchThread()) return c.call();
			final Object[] out = {null};
			final Exception[] err = {null};
			javax.swing.SwingUtilities.invokeAndWait(new Runnable() {
				public void run() { try { out[0] = c.call(); } catch (Exception e) { err[0] = e; } }
			});
			if (err[0] != null) throw err[0];
			return (T) out[0];
		} catch (RuntimeException e) {
			throw e;
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static boolean confirm(final String message, final String title) {
		return onEdt(new java.util.concurrent.Callable<Boolean>() { public Boolean call() {
			return JOptionPane.showConfirmDialog(null, message, title, JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
		}});
	}
	/** Yes or No, starting on No: for anything that can't be undone (selling, junking, retiring). Closing the window means No. */
	public static boolean confirmNo(java.awt.Component owner, String message, String title) {
		Object[] options = {"Yes", "No"};
		return JOptionPane.showOptionDialog(owner, message, title, JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[1]) == 0;
	}
	/** Something the player can't do just now (no room, already gone): a notice, not an error (6.28, heromedel: they came up as Error). */
	public static void showNotice(final String message, final String title) {
		onEdt(new java.util.concurrent.Callable<Void>() { public Void call() {
			JOptionPane.showMessageDialog(null, message, title, JOptionPane.INFORMATION_MESSAGE);
			return null;
		}});
	}
	public static void showErrorDialog(final String message) {
		onEdt(new java.util.concurrent.Callable<Void>() { public Void call() {
			JOptionPane.showMessageDialog(null, wrap(message, 100), "Error", JOptionPane.ERROR_MESSAGE);
			return null;
		}});
	}
	/** Long lines broken after a space or a path's separator: a long path ran off the screen, the reason after it unseen (heromedel, 5.44). */
	static String wrap(String text, int width) {
		if (text == null || text.startsWith("<html>")) return text;
		StringBuilder out = new StringBuilder();
		for (String line : text.split("\n", -1)) {
			while (line.length() > width) {
				int cut = Math.max(line.lastIndexOf(' ', width - 1), Math.max(line.lastIndexOf('\\', width - 1), line.lastIndexOf('/', width - 1))) + 1;
				if (cut < width / 2) cut = width; // nowhere to break near the end: broken at the width
				out.append(line, 0, cut).append('\n');
				line = line.substring(cut);
			}
			out.append(line).append('\n');
		}
		return out.substring(0, out.length() - 1);
	}

	// ---- FTL itself ----

	/** Starts FTL outside the dock (true if it was started). */
	public static boolean launchFTL() { return launchFTL(false); }
	/** Starts FTL (true if it was started: the docked view waits for its window then); outside the dock, with the screen chosen in Settings (5.80). */
	public static boolean launchFTL(boolean docked) {
		// one FTL at a time (heromedel, 6.57): a second copy would play the same saves (the docked launch docks the one running instead)
		if (!docked && GameGuard.isFtlRunning()) {
			showNotice("FTL is running already. Switch to its window to play (Alt+Tab), or close it before launching it again.", "Launch FTL");
			return false;
		}
		// a retrofitted ship can't load without the companion mod: don't let FTL try
		File cont = new File(save_location, "continue.sav");
		if (cont.exists()) {
			List<String> missing = Retrofit.missingBlueprints(cont); // against ftl.dat as it is now (PatchState)
			if (!missing.isEmpty()) { // one blueprint a line, her name first (heromedel, 5.70: the list ran on in one long line)
				String name = "The boarded ship";
				try { name = savedGameParser.readSavedGame(cont).getPlayerShipName(); } catch (Exception e) { }
				StringBuilder sb = new StringBuilder(name + " can't fly yet: FTL doesn't have " + (missing.size() == 1 ? homeplanet.model.Words.her() + " blueprint" : "these blueprints") + " from the " + Retrofit.MOD_NAME + ".\n");
				for (String id : missing) sb.append("\n    ").append(Retrofit.described(id));
				sb.append("\n\nSend the mod to FTL via Slipstream (Settings > Mods > Patch mods), then launch again. Or board a different ship.");
				final String says = sb.toString();
				onEdt(new java.util.concurrent.Callable<Void>() { public Void call() {
					JOptionPane.showMessageDialog(null, says, "Launch FTL", JOptionPane.WARNING_MESSAGE);
					return null;
				} });
				return false;
			}
		}
		String empty = noOneAboard(cont);
		if (empty != null) { showErrorDialog(empty); return false; }
		if (!docked) {
			try { FtlDock.prepareUndocked(); }
			catch (IOException e) { log.warn("Could not set FTL's screen in its settings.ini: {}", e.toString()); showErrorDialog("The Home Planet Station could not set FTL's screen in its settings.ini:\n" + e.getMessage() + "\n\nFTL starts as it was set."); }
		}
		Music.stop(); // FTL has its own music
		boolean dx = directX();
		boolean gaming = docked && FtlDock.gamingMode(); // started by the station: Steam would switch Gaming Mode's one screen to it (7.17)
		if (launchThroughSteam && !gaming) {
			String steamUri = steamUri(dx);
			log.debug("Running FTL through Steam{}: {}", dx ? ", with DirectX" : "", steamUri);
			try {
				if (System.getProperty("os.name").startsWith("Windows")) new ProcessBuilder("cmd", "/c", "start", "", steamUri).start();
				else Links.browse(new java.net.URI(steamUri));
			} catch (Exception ex) {
				log.error("Could not launch FTL through Steam.", ex);
				showErrorDialog("The Home Planet Station could not launch FTL through Steam:\n" + ex);
				return false;
			}
			return true;
		}
		// FTL 1.6+ keeps FTLGame.exe beside ftl.dat; older versions had it one folder up from resources/
		File ftl = FTLUtilities.findGameExe(datsPath);
		if (ftl == null) {
			log.warn("Could not find the FTL executable near {}", datsPath);
			showErrorDialog("The Home Planet Station could not find FTL's executable near:\n" + datsPath + "\n\nCheck the game folder in Settings.");
			return false;
		}
		List<String> cmd = exeCommand(ftl, dx);
		log.debug("Running FTL{}: {}", dx ? ", with DirectX" : "", cmd);
		try {
			ProcessBuilder builder = new ProcessBuilder(cmd);
			builder.directory(ftl.getParentFile()); // the exe expects its own folder as the working directory
			if (gaming) builder.environment().put("SteamAppId", FTLUtilities.STEAM_APPID_FTL); // Steam counts it as FTL: its time and achievements
			builder.start();
			return true;
		} catch (IOException ex) {
			log.error("An exception occurred while executing FTL.", ex);
			showErrorDialog("FTL could not be started:\n" + ex);
			return false;
		}
	}

	/** The DirectX option, on Windows only: FTL's Mac and Linux builds have no Direct3D. */
	public static boolean directX() { return launchDirectX && System.getProperty("os.name", "").startsWith("Windows"); }
	/** Steam's link for FTL: steam://run carries the -directx switch, steam://rungameid can carry none. */
	public static String steamUri(boolean directX) {
		return directX ? "steam://run/" + FTLUtilities.STEAM_APPID_FTL + "//-directx/" : "steam://rungameid/" + FTLUtilities.STEAM_APPID_FTL;
	}
	/** FTL's own program, with -directx when asked. */
	public static List<String> exeCommand(File exe, boolean directX) {
		List<String> cmd = new java.util.ArrayList<String>();
		cmd.add(exe.getAbsolutePath());
		if (directX) cmd.add("-directx");
		return cmd;
	}

	/**
	 * FTL ends a game the moment no crew is alive, so a boarded ship with no one aboard (the Collective's derelict)
	 * mustn't fly. Why not, or null if she may (or there's no boarded ship to check).
	 */
	public static String noOneAboard(File cont) {
		if (cont == null || !cont.isFile()) return null;
		try {
			net.blerf.ftl.parser.SavedGameParser.SavedGameState g = savedGameParser.readSavedGame(cont);
			if (!homeplanet.parser.SaveHelper.getOwnCrew(g.getPlayerShip()).isEmpty()) return null;
			return g.getPlayerShipName() + " has no one aboard, and FTL would end " + homeplanet.model.Words.her() + " journey the moment " + homeplanet.model.Words.she() + " launched.\n\n"
					+ "Open the Cargo Bay and move at least one crew member to " + homeplanet.model.Words.herObj() + " (from the Cargo Hold or another ship), then launch FTL.";
		} catch (Exception e) {
			return null; // unreadable: FTL will say so itself
		}
	}

	// ---- finding FTL ----

	/** FTL's data folder: the one in the cfg while it still holds the game's files, else the usual places (asked to confirm), else the player's choice. */
	private static File gameFolder() {
		File kept = keptFolder("ftlDatsPath");
		if (kept != null && FTLUtilities.isDatsDirValid(kept)) return kept;
		File found = FTLUtilities.findDatsDir(); // the usual Steam, GOG and Humble folders
		if (found == null) found = steamLibraryFtl(); // Steam's other libraries: a Steam Deck's SD card, a second drive (7.13)
		if (found != null && confirmFound("files", found)) return found;
		return promptForFtlPath();
	}
	/** FTL in any Steam library: the Linux build keeps its data in data/, the Windows build (Proton's too) beside its program. */
	private static File steamLibraryFtl() {
		for (File lib : SteamLibraries.steamapps()) {
			File ftl = new File(lib, SteamLibraries.FTL_FOLDER);
			for (File dir : new File[] {new File(ftl, "data"), ftl}) if (FTLUtilities.isDatsDirValid(dir)) return dir;
		}
		return null;
	}
	/** FTL's saves folder: the one in the cfg, else where FTL keeps its saves (asked to confirm, unless the station's own is there), else the player's choice. */
	private static File savesFolder() {
		File kept = keptFolder("ftlSavePath");
		if (kept != null) return kept;
		if (secondStation) {
			// a second station needs saves of its own: never the first station's folder, so it's always chosen
			onEdt(new java.util.concurrent.Callable<Void>() { public Void call() {
				JOptionPane.showMessageDialog(null, "This is a second Home Planet Station, for trying Long Range Comm. on one computer.\n\n"
						+ "Choose a saves folder for it that the first station doesn't use: a copy of your FTL saves folder works well.",
						"Second station", JOptionPane.INFORMATION_MESSAGE);
				return null;
			} });
			return promptForSavePath();
		}
		File found = null;
		for (File dir : savesPlaces()) if (dir.isDirectory() && hasAny(dir, SAVE_FILES)) { found = dir; break; }
		// the station's own (its settings or its fleet there): a new release folder takes it without asking (6.55, heromedel)
		if (found != null && (new File(found, STATION_CFG).isFile() || new File(found, Vault.FOLDER).isDirectory())) return found;
		if (found != null && confirmFound("saves", found)) return found;
		return promptForSavePath();
	}
	/** A folder named in the cfg, if it's there and still a folder. */
	private static File keptFolder(String key) {
		String path = config.getProperty(key, "");
		File f = path.isEmpty() ? null : new File(path);
		return f != null && f.isDirectory() ? f : null;
	}
	private static boolean confirmFound(String what, File dir) {
		return confirm("The Home Planet Station found FTL's " + what + " in:\n" + dir.getPath() + "\n\nIs this correct?", "Confirm");
	}
	/** The files that mark FTL's saves folder: the profile (ae_prof.sav from FTL 1.5.4, prof.sav before) or a game in progress. */
	private static final String[] SAVE_FILES = {"ae_prof.sav", "prof.sav", "continue.sav"};
	private static boolean hasAny(File dir, String[] names) {
		for (String n : names) if (new File(dir, n).isFile()) return true;
		return false;
	}
	/** Where FTL keeps its saves on each system, then the Windows FTL's under Proton in each Steam library (7.13). */
	private static List<File> savesPlaces() {
		List<File> out = new ArrayList<File>();
		out.add(new File(home(), "Documents/My Games/FasterThanLight")); // Windows
		out.add(new File(home(), "My Documents/My Games/FasterThanLight")); // Windows XP
		out.add(linuxSaves()); // Linux, the Steam Deck included
		out.add(new File(home(), "Library/Application Support/FasterThanLight")); // macOS
		for (File lib : SteamLibraries.steamapps()) out.add(new File(lib, SteamLibraries.PROTON_SAVES));
		return out;
	}
	private static File home() { return new File(System.getProperty("user.home")); }
	private static File linuxSaves() {
		String xdg = System.getenv("XDG_DATA_HOME");
		return new File(xdg != null ? xdg : home() + "/.local/share", "FasterThanLight");
	}
	/** Where the saves usually are on this system, for the player picking them by hand. */
	private static String usualSaves() {
		String os = System.getProperty("os.name", "");
		if (os.startsWith("Windows")) return "Documents/My Games/FasterThanLight";
		if (os.contains("OS X") || os.startsWith("Mac")) return "~/Library/Application Support/FasterThanLight";
		return linuxSaves().getPath().replace(System.getProperty("user.home"), "~")
				+ "\n(or, for the Windows FTL through Proton, " + SteamLibraries.PROTON_SAVES + " in Steam's steamapps folder)";
	}

	/** Asks for FTL's data: ftl.dat (or an older data.dat), or FTL.app on a Mac. Null if none was chosen, or it isn't FTL's. */
	public static File promptForFtlPath() {
		File f = choose("The Home Planet Station's interface draws its images and data from FTL,\nbut its search could not find FTL's files on its own.\n\n"
				+ "Select 'ftl.dat' in your FTL folder (FTL 1.6 and newer),\nor '(FTL dir)/resources/data.dat' for older versions,\nor 'FTL.app' on a Mac.",
				"FTL Not Found", "Find ftl.dat, data.dat or FTL.app", "FTL Resources (ftl.dat; data.dat; FTL.app)", "ftl.dat", "data.dat", "FTL.app");
		if (f == null) return null;
		File dir = f.isDirectory() ? new File(f, "Contents/Resources") : f.getParentFile(); // FTL.app keeps its data inside
		return dir != null && FTLUtilities.isDatsDirValid(dir) ? dir : null;
	}
	/** Asks for FTL's saves folder, by one of its files. Null if none was chosen. */
	public static File promptForSavePath() {
		File f = choose("The Home Planet Station sends ships out using FTL's saves, but its search could not find FTL's saves folder on its own.\n\n"
				+ "Select continue.sav (or ae_prof.sav) in " + usualSaves() + ".",
				"FTL Save Not Found", "Find continue.sav or ae_prof.sav", "FTL save files (continue.sav, ae_prof.sav, prof.sav)", SAVE_FILES);
		File dir = f == null ? null : f.getParentFile();
		return dir != null && dir.isDirectory() ? dir : null;
	}
	/** Says why, then opens a file chooser showing only the named files (and folders to find them in). The file chosen, or null. */
	private static File choose(final String why, final String whyTitle, final String title, final String description, final String... names) {
		return onEdt(new java.util.concurrent.Callable<File>() { public File call() {
			JOptionPane.showMessageDialog(null, why, whyTitle, JOptionPane.INFORMATION_MESSAGE);
			final List<String> wanted = java.util.Arrays.asList(names);
			JFileChooser fc = new JFileChooser();
			fc.setDialogTitle(title);
			fc.setFileHidingEnabled(false);
			fc.addChoosableFileFilter(new FileFilter() {
				@Override public String getDescription() { return description; }
				@Override public boolean accept(File f) { return f.isDirectory() || wanted.contains(f.getName()); }
			});
			return fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION ? fc.getSelectedFile() : null;
		}});
	}

	/** The folder the program runs from: the jar's, or the working directory when that can't be told. */
	public static File appDir() {
		try {
			File jar = new File(HomePlanet.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			if (jar.isFile()) return jar.getAbsoluteFile().getParentFile();
		} catch (Exception e) { }
		return new File(".").getAbsoluteFile().getParentFile();
	}

	// ---- logging: the console, and a file per run in logs/ beside the program ----

	private static File logDir;
	private static final int KEEP_LOGS = 8;
	/** Where the log files go (null if none could be opened). */
	public static File logDir() { return logDir; }
	private static ch.qos.logback.classic.Logger rootLogger() {
		org.slf4j.Logger root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
		return root instanceof ch.qos.logback.classic.Logger ? (ch.qos.logback.classic.Logger) root : null;
	}
	/**
	 * Opens this run's log file: logs/home-planet-<date>-<time>.log beside the program, the last {@link #KEEP_LOGS} kept.
	 * Warnings and errors always go in it; everything does when debug logging is on. The console shows only what debug
	 * logging allows, as before.
	 */
	private static void startFileLog() {
		ch.qos.logback.classic.Logger root = rootLogger();
		if (root == null) return;
		try {
			File dir = new File(appDir(), "logs");
			dir.mkdirs();
			File[] old = dir.listFiles(new java.io.FilenameFilter() {
				public boolean accept(File d, String n) { return n.startsWith("home-planet-") && n.endsWith(".log"); }
			});
			if (old != null && old.length >= KEEP_LOGS) {
				java.util.Arrays.sort(old);
				for (int i = 0; i <= old.length - KEEP_LOGS; i++) old[i].delete();
			}
			File f = new File(dir, "home-planet-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date()) + ".log");
			ch.qos.logback.classic.LoggerContext ctx = root.getLoggerContext();
			ch.qos.logback.classic.encoder.PatternLayoutEncoder enc = new ch.qos.logback.classic.encoder.PatternLayoutEncoder();
			enc.setContext(ctx);
			enc.setPattern("%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level %logger{0} - %msg%n");
			enc.start();
			ch.qos.logback.core.FileAppender<ch.qos.logback.classic.spi.ILoggingEvent> app = new ch.qos.logback.core.FileAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
			app.setContext(ctx);
			app.setName("FILE");
			app.setFile(f.getPath());
			app.setEncoder(enc);
			app.start();
			root.addAppender(app);
			root.setLevel(ch.qos.logback.classic.Level.DEBUG); // the appenders' own thresholds decide what's kept
			logDir = dir;
		} catch (Exception e) {
			System.err.println("No log file: " + e);
		}
	}
	private static void threshold(ch.qos.logback.core.Appender<ch.qos.logback.classic.spi.ILoggingEvent> app, ch.qos.logback.classic.Level level) {
		if (app == null) return;
		app.clearAllFilters();
		ch.qos.logback.classic.filter.ThresholdFilter f = new ch.qos.logback.classic.filter.ThresholdFilter();
		f.setLevel(level.toString());
		f.start();
		app.addFilter(f);
	}
	/** Turns debug logging on or off (off by default): the log file then keeps everything (and so does a console, when started from one). */
	public static void setDebugLogging(boolean debug) {
		debugLogging = debug;
		ch.qos.logback.classic.Logger root = rootLogger();
		if (root == null) return;
		if (logDir == null) { root.setLevel(debug ? ch.qos.logback.classic.Level.DEBUG : ch.qos.logback.classic.Level.WARN); return; }
		threshold(root.getAppender("CONSOLE"), debug ? ch.qos.logback.classic.Level.DEBUG : ch.qos.logback.classic.Level.WARN);
		threshold(root.getAppender("FILE"), debug ? ch.qos.logback.classic.Level.DEBUG : ch.qos.logback.classic.Level.INFO);
	}
}
