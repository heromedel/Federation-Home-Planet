package homeplanet.vault;

import java.io.File;

import net.blerf.ftl.parser.SavedGameParser.SavedGameState;

import homeplanet.core.HomePlanet;
import homeplanet.core.SafeFiles;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One ship the station knows about: a save file in the vault (docked or in the junkyard), or the one FTL is
 * flying (continue.sav). Her id never changes, whatever file she's in, so the log and the history folder can
 * follow her. The two storage holds are ships too, of a kind (see {@link State#STORAGE}).
 */
public final class Ship {
	private static final Logger log = LoggerFactory.getLogger(Ship.class);

	public enum State {
		/** In the vault's ships folder, waiting at the Space Dock. */
		DOCKED("docked"),
		/** The ship FTL flies: her save is continue.sav in FTL's own folder. At most one ship is boarded. */
		BOARDED("boarded"),
		/** Disbanded: in the vault's junkyard folder, awaiting salvage or scrap. */
		JUNKED("junked"),
		/** A storage hold (the Cargo Hold): a save FTL never loads, used as a warehouse. */
		STORAGE("storage");
		public final String key;
		State(String key) { this.key = key; }
		public static State of(String key) {
			for (State s : values()) if (s.key.equals(key)) return s;
			return DOCKED;
		}
	}

	public final String id;
	/** Her name, as last read from the save (kept in the manifest so an unreadable save still shows a name). */
	public String name;
	public State state;
	/** Whether the save is an Advanced Edition one (a ship trades only with her own kind of storage). */
	public boolean dlc;
	/** Fingerprint of the file as last written or seen, to notice when FTL changed it. */
	public String hash = "";
	/**
	 * The boarded ship as the station last saw her (model, name, and the journey's totals, which only go up), so a
	 * continue.sav that isn't her (FTL's New Game) is noticed. Empty until first seen.
	 */
	String marks = "";
	/** A ship The Home Planet Station didn't commission: a continue.sav it didn't know (Immersive Mode asks about her). */
	public boolean stranger;
	/**
	 * Where the station last set her out (sector|beacon: commissioned, a New Journey, rescued): until she leaves that
	 * beacon she counts as still at The Home Planet Station, and may trade. Empty otherwise.
	 */
	String fresh = "";
	/** How she came into the fleet (6.10: "commissioned.6.10.20261008-174200"), kept in her record; empty until known. */
	String origin = "";

	private Object parsed;     // her save, read from her file; for the Cargo Hold, its Hold (7.24)
	private String readError;
	private String readHash;   // the file the parsed save came from
	private String failedHash; // the file that couldn't be parsed (not tried again until it changes)

	Ship(String id, String name, State state, boolean dlc) {
		this.id = id;
		this.name = name;
		this.state = state;
		this.dlc = dlc;
	}

	/** Where her save is right now. */
	public File file() {
		return Vault.get().fileOf(this);
	}

	/** Her save, parsed (and kept until the file changes). Null if it can't be read (see {@link #readError()}), and for the Cargo Hold, which has no save: see {@link #hold()}. */
	public SavedGameState save() { return isStorage() ? null : (SavedGameState) parsed(); }
	/** The Cargo Hold, parsed (and kept until the file changes); null for a ship, or if it can't be read. */
	public Hold hold() { return isStorage() ? (Hold) parsed() : null; }
	private synchronized Object parsed() {
		File f = file();
		if (!f.isFile()) { parsed = null; readError = "no file"; readHash = null; return null; }
		String h;
		try { h = SafeFiles.hash(f); } catch (Exception e) { h = null; }
		if (parsed != null && h != null && h.equals(readHash)) return parsed;
		if (parsed == null && h != null && h.equals(failedHash)) return null;
		parsed = null;
		readError = null;
		try {
			parsed = isStorage() ? Hold.read(f) : HomePlanet.savedGameParser.readSavedGame(f); // the Cargo Hold's is its xml (5.84)
			readHash = h;
			failedHash = null;
			named(parsed);
		} catch (Exception e) {
			// an IOException for an unknown format, a RuntimeException for a ship the game data doesn't have (mod missing)
			log.warn("Could not read {}: {}", f, e.toString());
			readError = e.toString();
			failedHash = h;
		}
		return parsed;
	}
	/** Her name and DLC flag, from what was read or written. */
	private void named(Object o) {
		if (o instanceof Hold) { name = ((Hold) o).name; dlc = ((Hold) o).dlc; }
		else if (o instanceof SavedGameState) { name = ((SavedGameState) o).getPlayerShipName(); dlc = ((SavedGameState) o).isDLCEnabled(); }
	}
	/** Why the save couldn't be read, or null. */
	public String readError() { return readError; }
	/** Reads her file now if it changed, for her name and DLC flag. */
	void read() { parsed(); }
	/** Forgets the parsed save (and any failure), so the next {@link #save()} reads the file again. */
	public synchronized void invalidate() { parsed = null; readHash = null; failedHash = null; }
	/** Takes a save (or the Cargo Hold) just written for her as the current one (no re-read needed). */
	synchronized void written(Object s, String hashNow) {
		parsed = isStorage() && s instanceof SavedGameState ? Hold.of((SavedGameState) s) : s;
		readHash = hashNow;
		hash = hashNow;
		named(parsed);
	}

	public boolean isStorage() { return state == State.STORAGE; }
	public boolean isBoarded() { return state == State.BOARDED; }

	@Override public String toString() { return name + " (" + id + ", " + state.key + ")"; }
}
