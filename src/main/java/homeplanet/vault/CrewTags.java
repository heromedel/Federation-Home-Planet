package homeplanet.vault;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.blerf.ftl.parser.SavedGameParser.CrewState;
import net.blerf.ftl.parser.SavedGameParser.SavedGameState;

import homeplanet.parser.SaveHelper;

/**
 * Who is aboard, by the crew register's id, kept in a ship's save (7.25, Plan AW): FTL's state variables, which FTL
 * keeps through everything it does (tested on Windows 1.6.14 and Linux 1.6.13), as the ship mark is kept:
 *
 *     fhp.crew.0 = 17, fhp.crew.1 = 4, ...   the ids of her crew, in the order they came aboard
 *
 * FTL never reorders a ship's crew: it takes out the dead and those who leave (the rest move up) and adds newcomers at
 * the end. So the list stays true in order while FTL flies her, even when someone in it is gone; the register lines her
 * crew up against it ({@link CrewRegister}), checking each one against their record, and never takes it on its word.
 * The station keeps it whenever it writes her save ({@link #carry}); another station's ids mean nothing here, so a
 * traded ship arrives without them ({@link ShipMark#strip(byte[])}).
 */
public final class CrewTags {
	private CrewTags() {}

	static final String PREFIX = "fhp.crew.";

	/** The ids her save lists, in order (empty if none). */
	public static List<Integer> ids(SavedGameState gs) {
		List<Integer> out = new ArrayList<Integer>();
		if (gs == null) return out;
		for (int n = 0; gs.getStateVars().containsKey(PREFIX + n); n++) out.add(gs.getStateVars().get(PREFIX + n));
		return out;
	}
	/** Lists these ids in her save, in place of any there. */
	static void set(SavedGameState gs, List<Integer> ids) {
		clear(gs);
		for (int n = 0; n < ids.size(); n++) gs.setStateVar(PREFIX + n, ids.get(n));
	}
	/** Takes the list off; true if there was one. */
	static boolean clear(SavedGameState gs) {
		boolean any = false;
		for (Iterator<String> it = gs.getStateVars().keySet().iterator(); it.hasNext(); ) if (it.next().startsWith(PREFIX)) { it.remove(); any = true; }
		return any;
	}

	/**
	 * Before the station writes her save: her crew who know their id (from the Cargo Hold, or identified in the Cargo
	 * Bay) are listed. When all of them know it, the list is exactly theirs; otherwise those not listed yet are added at
	 * the end, where FTL puts newcomers, and the rest is kept for the register to line up.
	 */
	static void carry(SavedGameState gs) {
		if (gs == null || gs.getPlayerShip() == null) return;
		List<CrewState> crew = SaveHelper.getOwnCrew(gs.getPlayerShip());
		List<Integer> was = ids(gs), now = new ArrayList<Integer>();
		boolean all = !crew.isEmpty();
		for (CrewState c : crew) if (c.getFhpId() < 0) all = false;
		if (!all) now.addAll(was);
		for (CrewState c : crew) if (c.getFhpId() >= 0 && (all || !now.contains(c.getFhpId()))) now.add(c.getFhpId());
		if (!now.equals(was)) set(gs, now);
	}
}
