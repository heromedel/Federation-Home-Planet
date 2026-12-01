package homeplanet.vault;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import homeplanet.core.SafeFiles;
import homeplanet.core.Store;
import net.blerf.ftl.parser.SavedGameParser.CrewState;
import net.blerf.ftl.parser.SavedGameParser.SavedGameState;

/**
 * The crew register (heromedel, 5.41): every crew member of a fleet with an id of the station's own, a file each
 * (6.0). Each look ({@link #sweep}) finds everyone where they are (the ships, the Junkyard's hulls, the Cargo Hold,
 * away on assignment, held captive) and matches them to the register. The Cargo Hold's file names its crew's ids
 * (7.20); a ship's crew are lined up against her order (7.25: her save's {@link CrewTags}, and the order the last look
 * found). The rest are matched by what never changes: race, sex and colouring, and the service record only grows; name
 * and last known place break ties.
 * A rename keeps the id. What changed since the last look (a move, a rename, an assignment, a capture) is written
 * against the id, a day each. Someone who can no longer be found is killed, retired or transferred only on solid evidence (a ship's
 * fate, the captives file, the station's own log since they were last seen); otherwise missing, until found again.
 */
public final class CrewRegister {
	private static final Logger log = LoggerFactory.getLogger(CrewRegister.class);
	private CrewRegister() { }

	private static final String NOTE = "The crew register: an id for every crew member of this fleet, and what became of them. Kept by The Home Planet Station.";

	public enum Status { PRESENT, CAPTIVE, MISSING, KILLED, RETIRED, TRANSFERRED }

	/** One crew member, as the register knows them. */
	public static final class Member {
		public final int id;
		public String name, race, title = "";
		public boolean male;
		String tints = "", record = "";
		/** Where they were last found ("ship:<id>", "hold", "away:<sector>", "captive"), and in words. */
		String place = "";
		public String where = "";
		public Status status = Status.PRESENT;
		/** Laid up in the infirmary (in the Cargo Hold): for the Present tab only, not kept. */
		public boolean laidUp;
		/** How far the event log had been read when they were last seen (a character offset in events.log, 5.91). */
		int at;
		public final List<Event> events = new ArrayList<Event>();
		/** Their whole record as last seen (skills, masteries, service, looks): to draw and describe them, gone or not. */
		final Map<String, String> rec = new LinkedHashMap<String, String>();
		/** The ships they served on, in order: each her name now, then the names she had before, oldest first, tab-separated (5.51; see {@link #shipOf}, {@link #formerNames}). */
		public final List<String> served = new ArrayList<String>();
		/** Who they served with (heromedel, 5.52): each one's id, and where (the ships by name, {@link #WITH_EXPEDITION} for an expedition). */
		public final Map<Integer, List<String>> with = new LinkedHashMap<Integer, List<String>>();
		/** The furthest sector they've been in aboard a ship in flight; -1 not known yet (counted from the next look, not made up). */
		int sector = -1;
		Member(int id) { this.id = id; }
		/** Them as last seen, as FTL's crew record (for their portrait and skills), or null if none is known. */
		public CrewState crew() {
			if (rec.isEmpty()) return null;
			try { return CrewRecord.crew(rec); } catch (Exception e) { return null; }
		}
		/** "Human", "Engi"...: the race as FTL shows it. */
		public String raceTitle() { return title != null && !title.isEmpty() ? title : homeplanet.model.Crew.raceTitle(race); }
	}
	/** Something that happened to a crew member, on a day (0 or less: before the career's first stardate). */
	public static final class Event {
		public final int day;
		public final String text;
		Event(int day, String text) { this.day = day; this.text = text; }
	}

	/** A crew member found on this look, and where. */
	private static final class Found {
		final String name, race, tints, record, place, where;
		String title = "", ship = "", party = "";
		/** Her sector (from 1) when aboard the ship FTL flies, else 0. */
		int sector;
		Map<String, String> fields;
		final boolean male;
		final int[] counts;
		/** In the Cargo Hold (7.20): the crew member as its file has them, and the register's id the file gives them (-1 none yet). */
		CrewState crew;
		int id = -1;
		Found(String name, String race, boolean male, String tints, int[] counts, String place, String where) {
			this.name = name; this.race = race; this.male = male; this.tints = tints; this.counts = counts; this.record = counts == null ? "" : join(counts);
			this.place = place; this.where = where;
		}
	}

	// ---- reading and writing the register (6.0, 5.83: a file per crew member) ----

	/** The register's own state (how far the logs were read, the next id), beside the crew files. */
	static final String REGISTER = "crew-register";
	static File registerFile(Vault v) { return Store.file(v.root, REGISTER); } // crew-register.xml (5.86; .txt at 5.83)
	/** Crew files sit in a crew/ folder inside whatever holds them: a ship's folder, the Cargo Hold's, expeditions/. */
	public static final String CREW_DIR = "crew";
	/** The folders crew files can be in, in the order they are read. */
	static List<File> crewDirs(Vault v) {
		List<File> out = new ArrayList<File>();
		for (File d : v.shipFolders()) out.add(new File(d, CREW_DIR));
		out.add(new File(v.cargoHoldDir(), CREW_DIR));
		out.add(new File(v.expeditionsDir(), CREW_DIR));
		out.add(new File(v.captivesDir(), CREW_DIR));
		out.add(v.captivesDir()); // 5.83 kept them there: read, and moved to crew/ at the next write
		out.add(memorialCrewDir(v));
		return out;
	}
	static File memorialCrewDir(Vault v) { return new File(v.memorialDir().getParentFile(), CREW_DIR); }
	/** Where a crew member's file belongs: with whatever holds them; the memorial once they're gone (missing included: found again, they move back). */
	static File folderFor(Vault v, Member m) {
		if (m.status == Status.PRESENT || m.status == Status.CAPTIVE) {
			if (m.place.startsWith("ship:")) {
				String id = m.place.substring(5);
				for (File d : v.shipFolders()) if (id.equals(ShipStore.idOf(d))) return new File(d, CREW_DIR);
			}
			if (m.place.equals("hold")) return new File(v.cargoHoldDir(), CREW_DIR);
			if (m.place.startsWith("away:")) return new File(v.expeditionsDir(), CREW_DIR);
			if (m.place.equals("captive")) return new File(v.captivesDir(), CREW_DIR);
		}
		return memorialCrewDir(v);
	}
	/** Where a ship received in a trade keeps her crew's files from the other station, until each is taken in (5.90). */
	public static final String ARRIVED = "arrived";
	/**
	 * A crew member new to the register aboard a ship received in a trade: her file from the other station, if one is
	 * waiting in that ship's crew/arrived/ (the same name and race; the same looks, record and sex count for more, so
	 * namesakes go to the likeliest); null if none.
	 */
	private static File arrived(Vault v, Found x, List<File> used) {
		if (!x.place.startsWith("ship:")) return null;
		String id = x.place.substring(5);
		for (File d : v.shipFolders()) {
			if (!id.equals(ShipStore.idOf(d))) continue;
			File[] fs = new File(new File(d, CREW_DIR), ARRIVED).listFiles();
			if (fs == null) return null;
			java.util.Arrays.sort(fs);
			File best = null;
			int bestScore = 0;
			for (File f : fs) {
				if (!f.isFile() || used.contains(f)) continue;
				Properties p = readCrewFile(f);
				if (p == null || !x.name.equals(p.getProperty("name")) || !x.race.equalsIgnoreCase(p.getProperty("race", ""))) continue;
				int score = 1 + (x.tints.equals(p.getProperty("tints", "")) ? 2 : 0) + (x.record.equals(p.getProperty("record", "")) ? 2 : 0) + (Boolean.toString(x.male).equals(p.getProperty("male")) ? 1 : 0);
				if (score > bestScore) { best = f; bestScore = score; }
			}
			return best;
		}
		return null;
	}
	/** A crew member's file as it is now, by their id; null if they have none. */
	public static File fileOf(Vault v, int id) { return crewFiles(v).get(id); }
	/** The register's own state file (how far the logs were read): for the harness, which ages it by hand. */
	public static File registerFileOf(Vault v) { return registerFile(v); }
	/** A crew member's file: their name (cleaned and capped, as a ship's) and their id. */
	static File fileFor(Vault v, Member m) { return new File(folderFor(v, m), ShipStore.stem(m.name, Integer.toString(m.id)) + ".xml"); }
	/** The id a crew file carries (after its name's last dot), or -1. */
	static int idOf(File f) {
		String n = f.getName();
		if (!n.endsWith(".xml")) return -1;
		n = n.substring(0, n.length() - 4);
		int dot = n.lastIndexOf('.');
		try { return Integer.parseInt(n.substring(dot + 1)); } catch (NumberFormatException e) { return -1; }
	}
	/** Every crew file there is, by id (the first found if a half-finished move left two). */
	static Map<Integer, File> crewFiles(Vault v) {
		Map<Integer, File> out = new LinkedHashMap<Integer, File>();
		for (File d : crewDirs(v)) {
			File[] fs = d.listFiles();
			if (fs == null) continue;
			java.util.Arrays.sort(fs);
			for (File f : fs) {
				int id = f.isFile() ? idOf(f) : -1;
				if (id < 1) continue;
				if (out.containsKey(id)) log.warn("Two files for crew member {}: {} and {} (the first is read)", id, out.get(id), f);
				else out.put(id, f);
			}
		}
		return out;
	}
	/** The crew files read last, by file, with the size and time they had then: the register is read often, and files rarely change. */
	private static final Map<File, Object[]> CACHE = new java.util.HashMap<File, Object[]>();
	/** A crew file read as the register's keys (either form), or null if it can't be read. */
	public static Properties readFile(File f) { return readCrewFile(f); }
	private static Properties readCrewFile(File f) {
		Object[] c = CACHE.get(f);
		if (c != null && (Long) c[0] == f.lastModified() && (Long) c[1] == f.length()) return (Properties) c[2];
		Properties p;
		try { p = parseCrewFile(SafeFiles.read(f)); }
		catch (Exception e) { log.warn("Could not read the crew file {}: {}", f, e.toString()); return null; }
		CACHE.put(f, new Object[] {f.lastModified(), f.length(), p});
		return p;
	}
	/** A crew file read as the register's keys (name, race, place, served, with.N, e.N, their record as rec.*): its tags (6.11). */
	static Properties parseCrewFile(byte[] bytes) throws IOException {
		org.w3c.dom.Element crew;
		try { crew = homeplanet.parser.XmlText.parse(bytes); }
		catch (IOException e) { throw new IOException("not a crew file: " + e.getMessage(), e); }
		if (!"crew".equals(crew.getTagName())) throw new IOException("not a crew file");
		Properties p = new Properties();
		for (org.w3c.dom.Element e : CrewRecord.children(crew)) {
			String tag = e.getTagName();
			List<org.w3c.dom.Element> inner = CrewRecord.children(e);
			if (tag.equals("served")) {
				List<String> ships = new ArrayList<String>();
				for (org.w3c.dom.Element sh : inner) {
					StringBuilder one = new StringBuilder();
					for (org.w3c.dom.Element n : CrewRecord.children(sh)) one.append(one.length() == 0 && n.getTagName().equals("name") ? "" : "\t").append(n.getTextContent());
					ships.add(one.toString());
				}
				if (!ships.isEmpty()) p.setProperty("served", String.join("|", ships));
			} else if (tag.equals("served_with")) {
				for (org.w3c.dom.Element w : inner) {
					String id = "";
					List<String> where = new ArrayList<String>();
					for (org.w3c.dom.Element n : CrewRecord.children(w)) { if (n.getTagName().equals("id")) id = n.getTextContent().trim(); else where.add(n.getTextContent()); }
					if (!id.isEmpty()) p.setProperty("with." + id, String.join("|", where));
				}
			} else if (tag.equals("events")) {
				int i = 0;
				for (org.w3c.dom.Element ev : inner) {
					String day = "0", text = "";
					for (org.w3c.dom.Element n : CrewRecord.children(ev)) { if (n.getTagName().equals("day")) day = n.getTextContent().trim(); else if (n.getTagName().equals("text")) text = n.getTextContent(); }
					p.setProperty("e." + i++, day + "|" + text);
				}
			} else if (tag.equals("last_seen")) {
				for (Map.Entry<String, String> r : CrewRecord.fromTags(e).entrySet()) p.setProperty("rec." + r.getKey(), r.getValue());
			} else if (tag.equals("sex")) {
				p.setProperty("male", Boolean.toString(!"female".equals(e.getTextContent().trim())));
			} else if (inner.isEmpty()) {
				p.setProperty(tag, e.getTextContent());
			}
		}
		Map<String, String> rec = new LinkedHashMap<String, String>();
		for (String k : p.stringPropertyNames()) if (k.startsWith("rec.")) rec.put(k.substring(4), p.getProperty(k));
		if (p.getProperty("tints") == null) p.setProperty("tints", tintsOf(rec));
		if (p.getProperty("record") == null) p.setProperty("record", recordOf(rec));
		return p;
	}
	/** Their looks as the register matches them (dots between), from their record as last seen; null if it has none. */
	private static String tintsOf(Map<String, String> rec) { String t = rec.get("tints"); return t == null ? null : t.replace(',', '.'); }
	/** Their service record as the register matches it (repairs, kills, evasions, jumps, masteries), from their record as last seen; null if it has none. */
	private static String recordOf(Map<String, String> rec) {
		StringBuilder b = new StringBuilder();
		for (String k : CrewRecord.COUNTS) { String n = rec.get("record." + k); if (n == null) return null; b.append(b.length() == 0 ? "" : ",").append(n); }
		return b.toString();
	}
	/**
	 * A member's file, as its bytes (6.11, heromedel's Plan O): plain tags, a tag for each thing known about them; their
	 * whole record as last seen in {@link CrewRecord}'s. Their place in the event log is left out when it is the
	 * register's own (6.01): most crew are seen at every look, and their files then don't change because the log grew.
	 */
	static byte[] crewXml(Member m, int registerAt) {
		StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\r\n");
		sb.append("<!-- ").append(homeplanet.parser.XmlText.comment(CrewRecord.safe(m.name))).append(": a crew member of this fleet. Kept by The Home Planet Station; edit by hand only when the station is closed. -->\r\n");
		sb.append("<crew>\r\n");
		String t = "\t";
		CrewRecord.tag(sb, t, "id", Integer.toString(m.id));
		CrewRecord.tag(sb, t, "name", m.name); CrewRecord.tag(sb, t, "race", m.race); CrewRecord.tag(sb, t, "title", m.title);
		CrewRecord.tag(sb, t, "sex", m.male ? "male" : "female");
		if (!m.tints.equals(tintsOf(m.rec))) CrewRecord.tag(sb, t, "tints", m.tints); // what they're known by, when their record as last seen doesn't say it
		if (!m.record.equals(recordOf(m.rec))) CrewRecord.tag(sb, t, "record", m.record);
		CrewRecord.tag(sb, t, "place", m.place); CrewRecord.tag(sb, t, "where", m.where); CrewRecord.tag(sb, t, "status", m.status.name());
		if (m.at != registerAt) CrewRecord.tag(sb, t, "at", Integer.toString(m.at));
		if (m.sector >= 0) CrewRecord.tag(sb, t, "sector", Integer.toString(m.sector));
		if (!m.rec.isEmpty()) {
			sb.append(t).append("<last_seen>\r\n");
			CrewRecord.tags(sb, t + t, m.rec);
			sb.append(t).append("</last_seen>\r\n");
		}
		if (!m.served.isEmpty()) {
			sb.append(t).append("<served>\r\n");
			for (String sh : m.served) {
				sb.append(t + t).append("<ship>");
				sb.append("<name>").append(CrewRecord.safe(shipOf(sh))).append("</name>");
				for (String f : formerNames(sh)) sb.append("<formerly>").append(CrewRecord.safe(f)).append("</formerly>");
				sb.append("</ship>\r\n");
			}
			sb.append(t).append("</served>\r\n");
		}
		if (!m.with.isEmpty()) {
			sb.append(t).append("<served_with>\r\n");
			for (Map.Entry<Integer, List<String>> w : m.with.entrySet()) {
				sb.append(t + t).append("<crew><id>").append(w.getKey()).append("</id>");
				for (String where : w.getValue()) sb.append("<where>").append(CrewRecord.safe(where)).append("</where>");
				sb.append("</crew>\r\n");
			}
			sb.append(t).append("</served_with>\r\n");
		}
		if (!m.events.isEmpty()) {
			sb.append(t).append("<events>\r\n");
			for (Event e : m.events) sb.append(t + t).append("<event><day>").append(e.day).append("</day><text>").append(CrewRecord.safe(e.text)).append("</text></event>\r\n");
			sb.append(t).append("</events>\r\n");
		}
		sb.append("</crew>\r\n");
		return sb.toString().getBytes(StandardCharsets.UTF_8);
	}
	/** In a member's {@link Member#with}: they went on an expedition together. */
	public static final String WITH_EXPEDITION = "@expedition";
	/** A ship in a member's {@link Member#served} list: her name now. */
	public static String shipOf(String entry) { int t = entry.indexOf('\t'); return t < 0 ? entry : entry.substring(0, t); }
	/** The names she had before, oldest first (empty if never renamed). */
	public static List<String> formerNames(String entry) {
		List<String> out = new ArrayList<String>();
		String[] w = entry.split("\t");
		for (int i = 1; i < w.length; i++) if (!w[i].isEmpty()) out.add(w[i]);
		return out;
	}
	/** The ships served on, as kept: 2 since 5.51 (voyage logs and trades read, a renamed ship once); older lists are rebuilt once. */

	/** The register as it stands (empty if there's none yet). */
	public static synchronized List<Member> members(Vault v) {
		List<Member> out = new ArrayList<Member>();
		Properties reg = Store.read(registerFile(v));
		int registerAt = Store.num(reg, "seen.at", -1); // a member's file without a place has the register's; none known: -1, read as now (sweepNow)
		for (Map.Entry<Integer, File> e : crewFiles(v).entrySet()) {
			Properties p = readCrewFile(e.getValue());
			if (p != null && p.getProperty("name") != null) out.add(member(e.getKey(), p, "", registerAt));
		}
		Collections.sort(out, new Comparator<Member>() { public int compare(Member a, Member b) { return a.id - b.id; } });
		return out;
	}
	/** A member from their keys, each with this prefix (none in their own file). */
	private static Member member(int id, Properties p, String k, int registerAt) {
		{
			Member m = new Member(id);
			m.name = p.getProperty(k + "name");
			m.race = p.getProperty(k + "race", "human");
			m.title = p.getProperty(k + "title", "");
			m.male = !"false".equals(p.getProperty(k + "male"));
			m.tints = p.getProperty(k + "tints", "");
			m.record = p.getProperty(k + "record", "");
			m.place = p.getProperty(k + "place", "");
			m.where = p.getProperty(k + "where", "");
			String st = p.getProperty(k + "status", "PRESENT");
			try { m.status = Status.valueOf(st); } catch (IllegalArgumentException e) { m.status = Status.MISSING; }
			m.at = Store.num(p, k + "at", registerAt);
			for (String key : p.stringPropertyNames()) if (key.startsWith(k + "rec.")) m.rec.put(key.substring((k + "rec.").length()), p.getProperty(key));
			Map<String, String> f = CrewRecord.ordered(m.rec); m.rec.clear(); m.rec.putAll(f);
			String served = p.getProperty(k + "served", "");
			if (!served.isEmpty()) for (String sh : served.split("\\|")) m.served.add(sh);
			m.sector = Store.num(p, k + "sector", -1);
			for (String key : p.stringPropertyNames()) {
				if (!key.startsWith(k + "with.")) continue;
				try { m.with.put(Integer.parseInt(key.substring((k + "with.").length())), new ArrayList<String>(java.util.Arrays.asList(p.getProperty(key).split("\\|")))); }
				catch (NumberFormatException e) { /* not one of ours */ }
			}
			for (int i = 0; p.getProperty(k + "e." + i) != null; i++) {
				String e = p.getProperty(k + "e." + i);
				int bar = e.indexOf('|');
				try { m.events.add(new Event(Integer.parseInt(e.substring(0, bar)), e.substring(bar + 1))); } catch (RuntimeException x) { m.events.add(new Event(0, e)); }
			}
			return m;
		}
	}
	/** How far the event log had been read at the last look (for who's new and how they came): {at, unused}. */
	private static int[] seen(Vault v) {
		Properties p = Store.read(registerFile(v)); // unreadable: from the start
		return new int[] {Store.num(p, "seen.at", 0), 0};
	}
	/**
	 * Each ship's crew as the last look found them (7.25): "aboard.<ship id>" is their ids in her order, and
	 * "aboard.<ship id>.tags" the list her save had then ({@link CrewTags}). While her save's list is unchanged, the order
	 * found is the newer word (FTL adds and takes out crew without touching the list); once the station writes her
	 * save, its list is.
	 */
	private static Properties aboard(Vault v) {
		Properties out = new Properties(), p = Store.read(registerFile(v));
		for (String k : p.stringPropertyNames()) if (k.startsWith(ABOARD)) out.setProperty(k, p.getProperty(k));
		return out;
	}
	private static final String ABOARD = "aboard.";
	/** The register's own state, as its file's text ({@code aboard} null: each ship's crew order as filed). */
	private static String registerText(Vault v, List<Member> members, int at, Properties aboard) {
		Properties p = new Properties();
		p.setProperty("seen.at", Integer.toString(at));
		p.setProperty("next", Integer.toString(nextId(members)));
		p.putAll(aboard != null ? aboard : aboard(v));
		return new String(Store.xml(p, NOTE + " Each crew member has a file of their own, in a crew folder beside whatever holds them."), StandardCharsets.UTF_8);
	}
	/**
	 * Writes the register: each crew member's file where they are now (moved when they moved), the register's own state,
	 * as one protection note; a file that wouldn't change isn't written. The traded crew's files just taken in go in the same note ({@code arrivedUsed}, 6.87: deleted after the note before, so a stop
	 * between could have taken them in twice).
	 */
	private static void write(Vault v, List<Member> members, int histLen, int masterLen) throws IOException { write(v, members, histLen, masterLen, Collections.<File>emptyList(), null, null); }
	/**
	 * The crew files and the register in one note, with the Cargo Hold's file when the ids it gives its crew changed
	 * ({@code hold}, 7.20): written only if the hold is still as it was read, else its ids wait for the next look.
	 */
	private static void write(Vault v, List<Member> members, int histLen, int masterLen, List<File> arrivedUsed, Vault.HoldCopy hold, Properties aboard) throws IOException {
		try { write(v, members, histLen, masterLen, arrivedUsed, hold, aboard, true); }
		catch (Vault.StaleException e) { write(v, members, histLen, masterLen, arrivedUsed, hold, aboard, false); }
	}
	private static void write(Vault v, List<Member> members, int histLen, int masterLen, List<File> arrivedUsed, Vault.HoldCopy hold, Properties aboard, boolean withHold) throws IOException {
		Map<Integer, File> have = crewFiles(v);
		Vault.Transaction tx = v.begin("CREW_REGISTER");
		for (Member m : members) {
			File to = fileFor(v, m), was = have.get(m.id);
			byte[] bytes = crewXml(m, histLen);
			if (was != null && !was.getAbsoluteFile().equals(to.getAbsoluteFile())) tx.delete(was);
			if (was == null || !was.getAbsoluteFile().equals(to.getAbsoluteFile()) || !java.util.Arrays.equals(SafeFiles.read(was), bytes)) tx.put(to, bytes);
		}
		byte[] reg = registerText(v, members, histLen, aboard).getBytes(StandardCharsets.UTF_8);
		File rf = registerFile(v);
		if (!rf.isFile() || !java.util.Arrays.equals(SafeFiles.read(rf), reg)) tx.put(rf, reg);
		for (File f : arrivedUsed) tx.delete(f);
		if (hold != null && withHold) tx.put(hold.hold, hold.hash);
		tx.commit();
	}
	/**
	 * Everyone found where they are, matched to the register, and what changed written down. Run as the station takes
	 * stock; never throws (the register is a record, never in the way). Leaves everything as it was if any place
	 * couldn't be read (FTL saving, a damaged file): a crew member is never called missing on a misread.
	 */
	public static synchronized void sweep(Vault v) {
		try { sweepNow(v); }
		catch (Throwable t) { log.warn("The crew register could not take stock: {}", t.toString()); }
	}
	private static void sweepNow(Vault v) throws IOException {
		Vault.HoldCopy[] holdCopy = new Vault.HoldCopy[1];
		Map<String, List<Integer>> tags = new LinkedHashMap<String, List<Integer>>();
		List<Found> found = findAll(v, holdCopy, tags);
		if (found == null) return;
		boolean fresh = !registerFile(v).isFile();
		List<Member> members = members(v);
		int[] seen = seen(v);
		int today = Calendar.today(v);
		// what the station has logged, from the event log (5.91: the station log and the master log by character offset before)
		String events = text(homeplanet.core.EventLog.file(v));
		int histLen = events.length(), masterLen = 0;
		for (Member m : members) if (m.at < 0) m.at = histLen; // no place known (the register's own file unreadable): seen up to now, never the whole log again
		String hist = stationText(v, events);
		boolean changed = fresh;

		// the likeliest pairs first: a crew member is matched once, and to one entry
		List<Member> open = new ArrayList<Member>();
		for (Member m : members) if (m.status == Status.PRESENT || m.status == Status.CAPTIVE || m.status == Status.MISSING) open.add(m);
		Properties aboardWas = aboard(v);
		lineUp(found, tags, aboardWas, open);
		List<int[]> pairs = new ArrayList<int[]>();
		for (int i = 0; i < found.size(); i++) for (int j = 0; j < open.size(); j++) {
			int s = score(found.get(i), open.get(j));
			if (s > 0) pairs.add(new int[] {s, i, j});
		}
		Collections.sort(pairs, new Comparator<int[]>() { public int compare(int[] a, int[] b) { return a[0] != b[0] ? b[0] - a[0] : a[2] - b[2]; } });
		Member[] matchOf = new Member[found.size()];
		boolean[] taken = new boolean[open.size()];
		// the Cargo Hold's file names who each of its crew is (7.20): no guessing, so two alike to the last detail stay apart
		for (int i = 0; i < found.size(); i++) {
			if (found.get(i).id < 0) continue;
			for (int j = 0; j < open.size(); j++) if (!taken[j] && open.get(j).id == found.get(i).id) { matchOf[i] = open.get(j); taken[j] = true; break; }
		}
		for (int[] p : pairs) {
			if (matchOf[p[1]] != null || taken[p[2]]) continue;
			matchOf[p[1]] = open.get(p[2]);
			taken[p[2]] = true;
		}

		// those found: moved, renamed, back, ransomed, found again
		Member[] memberOf = new Member[found.size()];
		List<File> arrivedUsed = new ArrayList<File>();
		for (int i = 0; i < found.size(); i++) {
			Found x = found.get(i);
			Member m = matchOf[i];
			boolean known = m != null;
			if (m == null) {
				m = new Member(nextId(members));
				m.name = x.name; m.race = x.race; m.male = x.male;
				m.title = x.title;
				if (!fresh) m.events.add(new Event(today, joined(x, since(events, seen[0], true))));
				File came = arrived(v, x, arrivedUsed);
				if (came != null) { // she came in a trade: her past at the other station comes with her (5.90), before anything here
					Properties p = readCrewFile(came);
					Member theirs = p == null ? null : member(0, p, "", 0);
					if (theirs != null) {
						List<Event> before = new ArrayList<Event>();
						for (Event e : theirs.events) before.add(new Event(0, e.text)); // their days are another career's: Prior here
						m.events.addAll(0, before);
						m.served.addAll(theirs.served);
						if (m.title.isEmpty()) m.title = theirs.title;
					}
					arrivedUsed.add(came);
				}
				members.add(m);
			} else {
				if (!m.name.equals(x.name) && !onRecord(m.name, x.name)) {
					String rank = homeplanet.model.Rank.promotion(m.name, x.name); // a rank put on their name (heromedel, 5.52)
					m.events.add(new Event(today, rank != null ? "Promoted to " + rank + "." : "Now known as " + x.name + " (was " + m.name + ")."));
				}
				for (String e : milestones(m, x)) m.events.add(new Event(today, e));
				if (m.status == Status.MISSING) m.events.add(new Event(today, "Found again, " + x.where + "."));
				else if (!m.place.equals(x.place)) m.events.add(new Event(today, moved(m, x, m.place.startsWith("away:") ? since(events, m.at, true) : "")));
			}
			if (x.sector > 0) { // the first time ever in sector 5, and in sector 8, aboard a ship in flight; arriving where she already is counts for nothing
				if (known && m.sector >= 0 && m.place.equals(x.place))
					for (int at : new int[] {5, 8}) if (m.sector < at && x.sector >= at) m.events.add(new Event(today, "Reached sector " + at + " for the first time, aboard " + the(x.ship) + "."));
				if (x.sector > m.sector) { m.sector = x.sector; changed = true; }
			}
			memberOf[i] = m;
			Status now = x.place.equals("captive") ? Status.CAPTIVE : Status.PRESENT;
			String name = onRecord(m.name, x.name) ? m.name : x.name; // a rank given on the record alone stays there
			if (!m.name.equals(name) || m.status != now || !m.place.equals(x.place) || !m.where.equals(x.where) || !m.record.equals(x.record) || !m.tints.equals(x.tints)) changed = true;
			m.name = name; m.status = now; m.place = x.place; m.where = x.where; m.tints = x.tints; m.record = x.record;
			if (!x.title.isEmpty()) m.title = x.title;
			if (x.fields != null && !x.fields.equals(m.rec)) { m.rec.clear(); m.rec.putAll(x.fields); changed = true; }
			if (x.place.startsWith("ship:") && !x.ship.isEmpty() && (m.served.isEmpty() || !shipOf(m.served.get(m.served.size() - 1)).equals(x.ship))) { m.served.add(x.ship); changed = true; }
			m.at = histLen;
		}

		// who served with whom: everyone aboard the same ship, or out on the same expedition, has each other (heromedel, 5.52)
		Map<String, List<Integer>> together = new LinkedHashMap<String, List<Integer>>();
		for (int i = 0; i < found.size(); i++) {
			Found x = found.get(i);
			String k = x.place.startsWith("ship:") ? x.place : !x.party.isEmpty() ? x.party : null;
			if (k == null) continue;
			if (!together.containsKey(k)) together.put(k, new ArrayList<Integer>());
			together.get(k).add(i);
		}
		for (List<Integer> group : together.values()) {
			for (int a : group) for (int b : group) {
				if (a == b || memberOf[a] == memberOf[b]) continue;
				Found x = found.get(a);
				if (servedWith(memberOf[a], memberOf[b].id, x.place.startsWith("ship:") ? x.ship : WITH_EXPEDITION)) changed = true;
			}
		}

		// those not found: what became of them, on solid evidence only
		for (int j = 0; j < open.size(); j++) {
			if (taken[j]) continue;
			Member m = open.get(j);
			if (m.status == Status.MISSING) continue;
			String since = since(events, m.at, true), flown = since(events, m.at, false);
			String[] fate = fate(v, m, since, flown);
			m.status = Status.valueOf(fate[0]);
			m.events.add(new Event(today, fate[1]));
			if (m.status != Status.MISSING) m.where = fate[2];
			changed = true;
		}

		if (fresh) for (Member m : members) if (m.events.isEmpty() && m.status == Status.PRESENT) m.events.add(new Event(today, "On the station's records from this day, " + m.where + "."));
		if (renamedShips(v, hist, members)) changed = true;
		// the Cargo Hold's crew given the ids they were matched to, for every look after this one (7.20)
		boolean holdIds = false;
		for (int i = 0; i < found.size(); i++) {
			Found x = found.get(i);
			if (x.crew != null && memberOf[i] != null && x.crew.getFhpId() != memberOf[i].id) { x.crew.setFhpId(memberOf[i].id); holdIds = true; }
		}
		// each ship's crew in her order, for the next look to line up against (7.25)
		Properties aboard = new Properties();
		for (Map.Entry<String, List<Integer>> e : tags.entrySet()) {
			StringBuilder order = new StringBuilder();
			for (int i = 0; i < found.size(); i++) if (found.get(i).place.equals(e.getKey())) order.append(order.length() == 0 ? "" : ",").append(memberOf[i].id);
			String k = ABOARD + e.getKey().substring("ship:".length());
			aboard.setProperty(k, order.toString());
			aboard.setProperty(k + ".tags", joinIds(e.getValue()));
		}
		if (!aboard.equals(aboardWas)) changed = true;
		if (changed || holdIds || seen[0] != histLen || seen[1] != masterLen || !arrivedUsed.isEmpty()) write(v, members, histLen, masterLen, arrivedUsed, holdIds ? holdCopy[0] : null, aboard);
	}
	private static int nextId(List<Member> members) { int n = 1; for (Member m : members) n = Math.max(n, m.id + 1); return n; }

	/** Everyone, everywhere; null if any place couldn't be read just now. */
	private static List<Found> findAll(Vault v, Vault.HoldCopy[] holdCopy, Map<String, List<Integer>> tags) {
		List<Found> out = new ArrayList<Found>();
		Ship b = v.boarded();
		List<Ship> ships = new ArrayList<Ship>();
		if (b != null) ships.add(b);
		ships.addAll(v.docked());
		ships.addAll(v.junked());
		for (Ship s : ships) {
			if (v.ignoring(s)) continue; // an uncommissioned ship in Immersive Mode: her crew aren't the career's (heromedel, 5.54)
			if (!v.fileOf(s).isFile()) { if (s == b) return null; continue; } // continue.sav away: FTL is saving, or between runs
			SavedGameState gs = s.save();
			if (gs == null || gs.getPlayerShip() == null) return null;
			String where = s.state == Ship.State.JUNKED ? "aboard " + the(s.name) + ", in the Junkyard" : "aboard " + the(s.name);
			int sector = s == b ? gs.getSectorNumber() + 1 : 0;
			tags.put("ship:" + s.id, CrewTags.ids(gs));
			for (CrewState c : homeplanet.parser.SaveHelper.getOwnCrew(gs.getPlayerShip())) { Found x = found(c, "ship:" + s.id, where); x.ship = s.name; x.sector = sector; out.add(x); }
		}
		Ship hold = v.storageEntry();
		if (hold != null && v.fileOf(hold).isFile()) {
			Vault.HoldCopy hc; // a copy of its own, fingerprinted, so the ids given its crew can be written back safely
			try { hc = v.readHold(); } catch (IOException e) { return null; } // unreadable now (being saved): nothing changes this look
			holdCopy[0] = hc;
			for (CrewState c : hc.hold.ownCrew()) { Found x = found(c, "hold", "in the Cargo Hold"); x.crew = c; x.id = c.getFhpId(); out.add(x); }
		}
		Properties asg; // the file as it stands, without Expeditions' lock: never taken while taking stock
		try { asg = homeplanet.parser.Expeditions.asIs(v); } catch (IOException e) { return null; }
		{
			Properties p = asg;
			for (int i = 0; i < 64; i++) {
				String sectorId = p.getProperty("away." + i + ".sector");
				if (sectorId == null) continue;
				String sector = homeplanet.parser.Expeditions.sectorTitle(sectorId);
				for (int k = 0; p.getProperty("away." + i + ".crew." + k + ".name") != null; k++) {
					Map<String, String> fields = new LinkedHashMap<String, String>();
					String pre = "away." + i + ".crew." + k + ".";
					for (String key : p.stringPropertyNames()) if (key.startsWith(pre)) fields.put(key.substring(pre.length()), p.getProperty(key));
					CrewState c;
					try { c = CrewRecord.crew(fields); } catch (Exception e) { return null; }
					Found x = found(c, "away:" + sector, "on an expedition " + sectorPhrase(sector));
						x.party = "away." + i; // those sent out together
						out.add(x);
				}
			}
		}
		Properties cap;
		try { cap = homeplanet.parser.AwayCrew.captivesAsIs(v); } catch (IOException e) { return null; }
		{
			Properties p = cap;
			for (int i = 0; p.getProperty(i + ".name") != null; i++) {
				String state = p.getProperty(i + ".state", "held");
				if (!state.equals("held") && !state.equals("asked") && !state.equals("reminded")) continue;
				String captors = p.getProperty(i + ".captors", "pirates");
				Map<String, String> fields = new LinkedHashMap<String, String>();
				for (String k : p.stringPropertyNames()) if (k.startsWith(i + ".crew.")) fields.put(k.substring((i + ".crew.").length()), p.getProperty(k));
				CrewState c = null;
				try { if (!fields.isEmpty()) c = CrewRecord.crew(fields); } catch (Exception e) { c = null; }
				if (c != null) out.add(found(c, "captive", "held captive by " + captors));
				else out.add(new Found(p.getProperty(i + ".name"), p.getProperty(i + ".race", "human"), "true".equals(p.getProperty(i + ".male")), "", null, "captive", "held captive by " + captors));
			}
		}
		return out;
	}
	private static Found found(CrewState c, String place, String where) {
		StringBuilder t = new StringBuilder();
		List<Integer> tints = c.getSpriteTintIndeces();
		if (tints != null) for (Integer n : tints) t.append(t.length() == 0 ? "" : ".").append(n);
		int[] counts = {c.getRepairs(), c.getCombatKills(), c.getPilotedEvasions(), c.getJumpsSurvived(), c.getSkillMasteriesEarned()};
		Found x = new Found(c.getName(), c.getRace() == null ? "human" : c.getRace().getId(), c.isMale(), t.toString(), counts, place, where);
		try { x.title = homeplanet.model.Crew.raceTitle(c); } catch (RuntimeException e) { x.title = ""; } // FTL's own name for the race (Zoltan, Lanius)
		try { x.fields = CrewRecord.of(c); } catch (RuntimeException e) { x.fields = null; }
		return x;
	}

	/**
	 * How likely this is the one, or 0 if it can't be: race and sex never change; nor does the colouring; the service
	 * record only grows. Then the same record, the same name and the same place make it likelier.
	 */
	static int score(Found x, Member m) {
		if (!x.race.equals(m.race) || x.male != m.male) return 0;
		if (!x.tints.isEmpty() && !m.tints.isEmpty() && !x.tints.equals(m.tints)) return 0;
		int s = 1;
		if (x.counts != null && !m.record.isEmpty()) {
			String[] was = m.record.split(",");
			for (int i = 0; i < was.length && i < x.counts.length; i++) {
				try { if (x.counts[i] < Integer.parseInt(was[i])) return 0; } catch (NumberFormatException e) { /* an odd value: no say */ }
			}
			if (x.record.equals(m.record)) s += 4;
		}
		if (!x.tints.isEmpty() && x.tints.equals(m.tints)) s += 2;
		if (x.name.equals(m.name) || homeplanet.model.Rank.bare(x.name).equals(homeplanet.model.Rank.bare(m.name))) s += 8; // a rank on one name and not the other: the same name
		else { // a new name (renamed in the Cargo Bay): only on the whole service record, and the colouring or the place besides
			boolean record = x.counts != null && !m.record.isEmpty() && x.record.equals(m.record);
			boolean looks = !x.tints.isEmpty() && x.tints.equals(m.tints);
			if (!record || !(looks || x.place.equals(m.place))) return 0;
		}
		if (x.place.equals(m.place)) s += 2;
		return s;
	}

	/** One met another, there: true if it's new. */
	private static boolean servedWith(Member m, int other, String where) {
		List<String> l = m.with.get(other);
		if (l == null) m.with.put(other, l = new ArrayList<String>());
		if (l.contains(where)) return false;
		l.add(where);
		return true;
	}
	/**
	 * What they did since the last look worth a line in their career (heromedel, 5.52): a skill mastery earned, the first
	 * kill, a hundred jumps survived. Only against a look before: nothing is made up for a record first seen now.
	 */
	private static List<String> milestones(Member m, Found x) {
		List<String> out = new ArrayList<String>();
		if (x.fields == null || m.rec.isEmpty()) return out;
		for (int i = 0; i < 6; i++) {
			int was = intOr(m.rec.get("mastery." + CrewRecord.SKILLS[i])), now = intOr(x.fields.get("mastery." + CrewRecord.SKILLS[i]));
			if (was < 0 || now < 0) continue;
			if (was < 1 && now >= 1) out.add("Earned the first " + homeplanet.model.Crew.SKILL_TITLES[i] + " mastery.");
			if (was < 2 && now >= 2) out.add("Mastered " + homeplanet.model.Crew.SKILL_TITLES[i] + ".");
		}
		int kills0 = intOr(m.rec.get("record.kills")), kills = intOr(x.fields.get("record.kills")), jumps0 = intOr(m.rec.get("record.jumps")), jumps = intOr(x.fields.get("record.jumps"));
		String aboard = x.place.startsWith("ship:") ? ", aboard " + the(x.ship) : "";
		if (kills0 == 0 && kills > 0) out.add("First kill" + aboard + ".");
		if (jumps0 >= 0 && jumps0 < 100 && jumps >= 100) out.add("Survived a hundred jumps" + aboard + ".");
		return out;
	}
	private static int intOr(String s) { try { return Integer.parseInt(s.trim()); } catch (RuntimeException e) { return -1; } }

	/**
	 * Her crew, lost with her when FTL's New Game wrote over her, are back aboard (heromedel, 5.55): restored to the
	 * register as they were, the loss taken out of their careers.
	 */
	public static synchronized void shipBack(Vault v, Ship s) {
		try {
			List<Member> members = members(v);
			boolean changed = false;
			for (Member m : members) {
				if (m.status != Status.KILLED || !m.place.equals("ship:" + s.id)) continue;
				for (int i = m.events.size() - 1; i >= 0; i--) if (m.events.get(i).text.startsWith("Lost with ")) { m.events.remove(i); break; }
				m.status = Status.PRESENT;
				m.where = "aboard " + the(s.name);
				m.events.add(new Event(Calendar.today(v), "Back aboard " + the(s.name) + ": " + homeplanet.model.Words.she() + " was restored after FTL's New Game wrote over " + homeplanet.model.Words.herObj() + "."));
				changed = true;
			}
			if (changed) { int[] seen = seen(v); write(v, members, seen[0], seen[1]); }
			sweep(v);
		} catch (IOException e) { log.warn("Could not bring {}'s crew back to the register: {}", s, e.toString()); }
	}

	// ---- promotions (heromedel, 5.52) ----

	/** Their record wears a higher rank than the name found in a save: promoted where no save could be changed. */
	private static boolean onRecord(String record, String found) {
		return homeplanet.model.Rank.bare(record).equals(homeplanet.model.Rank.bare(found)) && homeplanet.model.Rank.worn(record) > homeplanet.model.Rank.worn(found);
	}
	/** The rank they're due ({@link homeplanet.model.Rank}), or -1: by their skills as they stand, or as last seen for those gone. */
	public static int rankDue(Member m) {
		CrewState c = m.crew();
		if (c == null) return -1;
		c.setName(m.name);
		return homeplanet.model.Rank.due(c);
	}
	/** The name their save has (their record can wear a rank it doesn't). */
	private static String savedName(Member m) { String n = m.rec.get("name"); return n == null ? m.name : n; }
	/** The save they're in that the station may change: the Cargo Hold, a ship of the fleet; null for anyone else (the rank goes on their record alone). */
	private static Ship saveOf(Vault v, Member m) {
		if (m.status != Status.PRESENT) return null;
		if (m.place.equals("hold")) return v.storageEntry();
		return m.place.startsWith("ship:") ? v.byId(m.place.substring(5)) : null;
	}
	/**
	 * The rank Promote gives them now, or -1: the rank they're due; else one their record wears and their save doesn't
	 * (promoted while away, back with their old name), to put on their name in FTL too.
	 */
	public static int rankToGive(Vault v, Member m) {
		int r = rankDue(m);
		if (r >= 0) return r;
		int worn = homeplanet.model.Rank.worn(m.name);
		return worn >= 0 && worn > homeplanet.model.Rank.worn(savedName(m)) && saveOf(v, m) != null ? worn : -1;
	}
	/** Why they can't be promoted just now, or null if they can: only while FTL is flying their ship. */
	public static String cannotPromote(Vault v, Member m) {
		Ship s = saveOf(v, m);
		if (s != null && s.isBoarded() && homeplanet.core.GameGuard.isFtlRunning()) return "Not while FTL is flying their ship: close FTL first, or promote them in the Cargo Bay.";
		return null;
	}
	/**
	 * Promotes them: the rank put on their name in their save (FTL shows it), logged as a crew rename; anyone the
	 * station has no save of to change (MIA, captive, away, gone, the KIA posthumously) on their record alone. Returns
	 * their name on the record.
	 */
	public static synchronized String promote(Vault v, int id) throws IOException {
		List<Member> members = members(v);
		Member m = null;
		for (Member x : members) if (x.id == id) m = x;
		int r = m == null ? -1 : rankToGive(v, m);
		if (r < 0) throw new IOException("No promotion is due.");
		String why = cannotPromote(v, m);
		if (why != null) throw new IOException(why);
		Ship s = saveOf(v, m);
		if (s == null) {
			String was = m.name;
			m.name = homeplanet.model.Rank.promoted(was, r);
			boolean dead = m.status == Status.KILLED;
			m.events.add(new Event(Calendar.today(v), (dead ? "Promoted posthumously to " : "Promoted to ") + homeplanet.model.Rank.TITLE[r] + "."));
			int[] seen = seen(v);
			write(v, members, seen[0], seen[1]);
			homeplanet.core.StationLog.entry("RENAME CREW", was + " -> " + m.name + "  (" + (dead ? "posthumously" : "on the record") + ")", null,
					homeplanet.core.Event.of("RENAME_CREW").put("what", "promoted").put("from", was).put("to", m.name).put("crew_id", m.id).put("race", m.race).put("rank", homeplanet.model.Rank.TITLE[r]).put("posthumously", dead));
			return m.name;
		}
		String was = savedName(m), now = homeplanet.model.Rank.promoted(was, r);
		boolean inHold = m.place.equals("hold");
		Vault.HoldCopy hc = inHold ? v.readHold() : null;
		Vault.Copy c = inHold ? null : v.readCopy(s);
		CrewState who = null; // the one the register knows: name, looks and service record
		for (CrewState x : inHold ? hc.hold.ownCrew() : homeplanet.parser.SaveHelper.getOwnCrew(c.save.getPlayerShip())) {
			Found f = found(x, m.place, m.where);
			if (x.getName().equals(was) && score(f, m) > 0 && (m.record.isEmpty() || f.record.equals(m.record))) { who = x; break; }
		}
		if (who == null) throw new IOException(was + " could not be found " + m.where + " just now; nothing was changed.");
		boolean worn = m.name.equals(now); // promoted on the record while away: this only puts it in her save
		who.setName(now);
		if (inHold) v.begin().put(hc.hold, hc.hash).commit();
		else v.begin().put(s, c.save, c.hash).commit();
		homeplanet.core.StationLog.entry("RENAME CREW", was + " -> " + now + "  (" + (inHold ? HOLD_NAME : s.name) + (worn ? "; on the record already" : "") + ")", null,
				homeplanet.core.Event.of("RENAME_CREW").put("what", "renamed").put("from", was).put("to", now).put("crew_id", m.id).put("race", m.race).put("place", m.place).put("ship_name", m.place.equals("hold") ? null : s.name).put("ship_id", m.place.equals("hold") ? null : s.id).put("on_record", worn ? "true" : null));
		sweep(v); // the register sees the new name: "Promoted to ..." (none if their record already wore it)
		return now;
	}

	/** Words for a move between looks ({@code recent}: the station log since their last look, for a detail's homecoming). */
	private static String moved(Member m, Found x, String recent) {
		if (x.place.equals("captive")) return "Taken captive; " + x.where + ".";
		if (m.place.equals("captive")) return "Ransomed; back " + x.where + ".";
		if (x.place.startsWith("away:")) return "Sent on an expedition " + sectorPhrase(x.place.substring(5)).replaceFirst("^in ", "to ") + ".";
		if (m.place.startsWith("away:")) return "Back from an expedition " + sectorPhrase(m.place.substring(5)) + homecoming(recent, m.name) + "; " + x.where + ".";
		if (x.place.equals("hold")) return "Moved to the Cargo Hold.";
		return "Assigned " + x.where.replaceFirst("^aboard ", "to ") + ".";
	}
	/** How a crew member new to the register came: the station's log since the last look says, else where they are. */
	private static String joined(Found x, String recent) {
		String peer = traded(recent, "received", x.name + " (" + x.title + ")");
		if (peer != null) return "Transferred from " + peer + "'s fleet; " + x.where + ".";
		for (String l : recent.split("\n")) {
			if (!l.contains("  HIRE  ") || !l.contains(x.name + " (")) continue;
			if (l.contains("rescued on an expedition")) return "Rescued on an expedition and signed on, serving " + x.where + ".";
			return "Hired, serving " + x.where + ".";
		}
		if (x.place.startsWith("ship:")) return "Came " + x.where + "."; // "Came aboard the Kestrel."
		return "Joined, serving " + x.where + ".";
	}
	/** {status, event, where} for someone no longer found anywhere. */
	private static String[] fate(Vault v, Member m, String since, String flown) {
		since = since.replace("\r", ""); flown = flown.replace("\r", ""); // the logs are written with \r\n on Windows
		String named = m.name + " (";
		String peer = traded(since, "gave: ", m.name + " (" + m.raceTitle() + ")"); // traded away over the Long Range (Cloud-C-BugsandFeedback's handoff, 5.47)
		if (peer != null) return new String[] {"TRANSFERRED", "Transferred to " + peer + "'s fleet.", "transferred to " + peer + "'s fleet"};
		for (String l : since.split("\n")) { // retired in the Cargo Bay
			if (l.startsWith("  ") && l.contains(named) && retireDetail(since, l)) return new String[] {"RETIRED", "Retired from the station's service.", "retired"};
		}
		for (String l : since.split("\n")) { // an expedition's end
			if (!l.contains("  EXPEDITION  ")) continue;
			if (listed(l, "killed: ", m.name) || listed(l, "did not come back: ", m.name)) return new String[] {"KILLED", "Killed on an expedition.", "killed on an expedition"};
		}
		if (m.place.equals("captive")) {
			{
				Properties p;
				try { p = homeplanet.parser.AwayCrew.captivesAsIs(v); } catch (IOException e) { p = new Properties(); }
				for (int i = 0; p.getProperty(i + ".name") != null; i++) {
					if (!m.name.equals(p.getProperty(i + ".name")) || !m.race.equals(p.getProperty(i + ".race", "human"))) continue;
					String st = p.getProperty(i + ".state", "");
					if (st.equals("gone") || st.equals("refused")) return new String[] {"KILLED", "Never ransomed: lost to " + p.getProperty(i + ".captors", "their captors") + ", presumed dead.", "presumed dead, never ransomed"};
				}
			}
		}
		if (m.place.startsWith("ship:")) {
			String id = m.place.substring(5);
			Ship s = v.byId(id);
			String shipName = m.where.replaceFirst("^aboard ", "").replaceFirst(", in the Junkyard$", "");
			if (s == null) {
				String f = fateOf(v, id);
				if (f.equals("LOST") || f.equals("DESTROYED")) return new String[] {"KILLED", "Lost with " + homeplanet.parser.ShipNames.the(shipName) + ".", "lost with " + homeplanet.parser.ShipNames.the(shipName)};
				if (f.equals("TRANSFERRED")) return new String[] {"TRANSFERRED", "Transferred with " + homeplanet.parser.ShipNames.the(shipName) + " to another fleet.", "transferred with " + homeplanet.parser.ShipNames.the(shipName)};
				if (!f.isEmpty() && !f.equals("SCRAPPED")) return new String[] {"TRANSFERRED", "Left the fleet with " + homeplanet.parser.ShipNames.the(shipName) + ".", "left the fleet with " + homeplanet.parser.ShipNames.the(shipName)};
			} else if (s.isBoarded() && flown.contains("Crew lost: ") && (listed(flown.replace("Crew lost: ", "\nCrew lost: "), "Crew lost: ", m.name + " (" + m.raceTitle() + ")")
					|| listed(flown.replace("Crew lost: ", "\nCrew lost: "), "Crew lost: ", m.name + " (" + homeplanet.model.Crew.racePeople(m.race) + ")"))) { // FTL's title (Rockman), or the voyage log's own word for the race (Rock): 5.61
				return new String[] {"KILLED", "Lost aboard " + the(shipName) + ".", "lost aboard " + the(shipName)};
			}
		}
		return new String[] {"MISSING", "Not found anywhere in the fleet: whereabouts unknown.", ""};
	}
	/**
	 * The commander a Long Range trade in this log text gave this crew member to ("gave: ...") or received them from
	 * ("received...: ..."), or null. The detail lists things joined with ", " and " and "; a crew member is "Name (Race)".
	 */
	private static String traded(String text, String label, String who) {
		String peer = null;
		for (String l : text.split("\n")) {
			if (!l.startsWith("  ")) {
				int at = l.indexOf("  LONG RANGE TRADE  with ");
				if (at < 0) { peer = null; continue; }
				String rest = l.substring(at + 25);
				int end = rest.indexOf("  (trade");
				peer = (end < 0 ? rest : rest.substring(0, end)).trim();
				continue;
			}
			if (peer == null) continue;
			String d = l.trim();
			if (!d.startsWith(label)) continue;
			int colon = d.indexOf(": ");
			if (colon < 0) continue;
			for (String one : d.substring(colon + 2).split(", | and ")) if (one.trim().equals(who)) return peer;
		}
		return null;
	}
	/** A RETIRE entry's detail line (the entry line above it says RETIRE). */
	private static boolean retireDetail(String text, String detail) {
		int at = text.indexOf(detail);
		if (at < 0) return false;
		int head = text.lastIndexOf("\n", at - 1);
		while (head > 0) {
			int start = text.lastIndexOf("\n", head - 1) + 1;
			String l = text.substring(start, head);
			if (!l.startsWith("  ")) return l.contains("  RETIRE  ");
			head = start - 1;
		}
		return text.startsWith("") && text.substring(0, Math.max(0, text.indexOf("\n"))).contains("  RETIRE  ");
	}
	/**
	 * What the station log's word of a detail's return says of this crew member (6.61): "; saved from death by Kenji,
	 * and laid up in the infirmary", "; to the infirmary", "; saved Ann's life", or nothing. The latest such line naming them.
	 */
	private static String homecoming(String recent, String name) {
		String found = null;
		for (String l : recent.replace("\r", "").split("\n")) if (l.contains("  EXPEDITION  ") && l.contains(" back from ") && listed(l.substring(0, l.indexOf(" back from ")).replaceFirst("^.*  EXPEDITION  ", ";"), ";", name)) found = l;
		if (found == null) return "";
		String by = null;
		List<String> savedOnes = new ArrayList<String>();
		for (String[] sv : saved(found)) { if (sv[0].equals(name)) by = sv[1]; if (sv[1].equals(name)) savedOnes.add(sv[0]); }
		return (by != null ? "; saved from death by " + by + ", and laid up in the infirmary" : listed(found, "to the infirmary: ", name) ? "; to the infirmary" : "")
				+ (savedOnes.isEmpty() ? "" : "; saved " + String.join(" and ", savedOnes) + (savedOnes.size() == 1 ? "'s life" : " from death"));
	}
	/** Who was saved by whom on an expedition ("; saved: Ann by Kenji, Bob by Joe", 6.61): pairs of saved and saver. */
	private static List<String[]> saved(String line) {
		List<String[]> out = new ArrayList<String[]>();
		int at = line.indexOf("; saved: ");
		if (at < 0) return out;
		String rest = line.substring(at + 9);
		int end = rest.indexOf(';'), nl = rest.indexOf('\n');
		if (nl >= 0 && (end < 0 || nl < end)) end = nl;
		for (String pair : (end < 0 ? rest : rest.substring(0, end)).split(", ")) {
			int by = pair.lastIndexOf(" by ");
			if (by > 0) out.add(new String[] {pair.substring(0, by).trim(), pair.substring(by + 4).trim()});
		}
		return out;
	}
	private static boolean listed(String line, String label, String name) {
		int at = line.indexOf(label);
		while (at >= 0) {
			String rest = line.substring(at + label.length());
			int end = rest.indexOf(';'), nl = rest.indexOf('\n');
			if (nl >= 0 && (end < 0 || nl < end)) end = nl;
			for (String n : (end < 0 ? rest : rest.substring(0, end)).split(",|\\|")) if (n.trim().equals(name)) return true;
			at = line.indexOf(label, at + 1);
		}
		return false;
	}
	private static String fateOf(Vault v, String id) {
		String[] f = ShipStore.fate(v.folderOfId(id));
		return f == null ? "" : f[0];
	}

	// ---- a new register: the logs read once, for what came before ----

	/**
	 * The station's log and the ships' voyage logs read once, by name, for what came before the register: the past of
	 * those found now, and those already gone (killed, lost, retired) as entries of their own. The past only: from now
	 * on everything is kept against the id.
	 */
	// ---- what the register reads: the event log (5.91; the station log and the master log, by character offset, before) ----

	/** An entry in the station log's own form, the one the register's readers know: its minute, its kind, its headline, then each detail on a line of its own. */
	private static void stationLines(StringBuilder sb, homeplanet.core.EventLog.Entry e) {
		sb.append(e.time.length() >= 16 ? e.time.substring(0, 16) : e.time).append("  ").append(e.kind.replace('_', ' '));
		String head = e.get("headline", "");
		if (!head.isEmpty()) sb.append("  ").append(head);
		sb.append('\n');
		for (String[] kv : e.fields()) if (kv[0].startsWith("detail.")) sb.append("  ").append(kv[1]).append('\n');
	}
	/** A voyage's crew joined or lost, as the voyage log said it ("Crew lost: Ash (Rockman), Bob (Human)"), from the event's fields; null for any other entry. */
	static String voyageLine(homeplanet.core.EventLog.Entry e) {
		String word = e.kind.equals("CREW_LOST") ? "Crew lost: " : e.kind.equals("CREW_JOINED") ? "Crew joined: " : null;
		if (word == null) return null;
		List<String> crew = e.all("crew"), race = e.all("race");
		if (crew.isEmpty() || crew.size() != race.size()) return e.human.startsWith(word) ? e.human : null; // an older line, read in with its own words
		StringBuilder sb = new StringBuilder(word);
		for (int i = 0; i < crew.size(); i++) sb.append(i == 0 ? "" : ", ").append(crew.get(i)).append(" (").append(race.get(i)).append(')');
		return sb.toString();
	}
	/** What the station logged after this point of the event log, in the station log's form (station) or as the voyages' crew lines (not station). */
	private static String since(String events, int at, boolean station) {
		String tail = at >= 0 && at <= events.length() ? events.substring(at) : events;
		StringBuilder sb = new StringBuilder();
		for (homeplanet.core.EventLog.Entry e : homeplanet.core.EventLog.parse(tail)) {
			if (station) { if ("station".equals(e.get("log"))) stationLines(sb, e); }
			else if ("voyage".equals(e.get("log"))) { String l = voyageLine(e); if (l != null) sb.append(l).append('\n'); }
		}
		return sb.toString();
	}
	/** The event log as last read here: its path, its text, its station entries in the station log's form, and its latest entry's time. */
	private static final Object[] WHOLE = {null, null, null, null};
	/**
	 * Every station entry, oldest first, in the station log's form (for the ships renamed, and the served lists rebuilt).
	 * The log only grows at its end, so when it has grown and nothing new is older than what was read, only the new
	 * entries are read and added (6.01: reading it whole was most of every look's time); otherwise it is read whole.
	 */
	private static String stationText(Vault v, String events) {
		String path = homeplanet.core.EventLog.file(v).getAbsolutePath();
		synchronized (WHOLE) {
			String was = path.equals(WHOLE[0]) ? (String) WHOLE[1] : null;
			if (was != null && was.equals(events)) return (String) WHOLE[2];
			if (was != null && events.length() > was.length() && was.endsWith("\n") && events.startsWith(was)) {
				List<homeplanet.core.EventLog.Entry> added = homeplanet.core.EventLog.sorted(homeplanet.core.EventLog.parse(events.substring(was.length())));
				String latest = (String) WHOLE[3];
				if (added.isEmpty() || latest == null || added.get(0).time.compareTo(latest) >= 0) {
					StringBuilder sb = new StringBuilder((String) WHOLE[2]);
					for (homeplanet.core.EventLog.Entry e : added) if ("station".equals(e.get("log"))) stationLines(sb, e);
					return keepWhole(path, events, sb.toString(), added.isEmpty() ? latest : added.get(added.size() - 1).time);
				}
			}
			StringBuilder sb = new StringBuilder();
			List<homeplanet.core.EventLog.Entry> all = homeplanet.core.EventLog.sorted(homeplanet.core.EventLog.parse(events));
			for (homeplanet.core.EventLog.Entry e : all) if ("station".equals(e.get("log"))) stationLines(sb, e);
			return keepWhole(path, events, sb.toString(), all.isEmpty() ? null : all.get(all.size() - 1).time);
		}
	}
	private static String keepWhole(String path, String events, String text, String latest) {
		WHOLE[0] = path; WHOLE[1] = events; WHOLE[2] = text; WHOLE[3] = latest;
		return text;
	}
	/** The station log's form of every station entry (for the harness, which holds it against the old station log). */
	public static String stationText(Vault v) { return stationText(v, text(homeplanet.core.EventLog.file(v))); }

	private static final String HOLD_NAME = Hold.NAME;
	private static final java.util.regex.Pattern RENAME = java.util.regex.Pattern.compile("^\\S+ \\S+  RENAME  (.+?) -> (.+?)  \\(([0-9a-f]+)\\)\\s*$");

	/**
	 * A ship renamed (the station log's RENAME, with her id) is one ship: in every list she's kept once, under her name
	 * now, with the names she had before. A name another ship has now, or more than one renamed ship had, is left alone.
	 */
	private static boolean renamedShips(Vault v, String hist, List<Member> members) {
		Map<String, List<String>> names = new LinkedHashMap<String, List<String>>(); // id -> her names, oldest first
		for (String l : hist.split("\r?\n")) {
			if (!l.contains("  RENAME  ")) continue; // the pattern only for the lines it can match: most of the history isn't a rename
			java.util.regex.Matcher x = RENAME.matcher(l);
			if (!x.find()) continue;
			List<String> n = names.get(x.group(3));
			if (n == null) names.put(x.group(3), n = new ArrayList<String>());
			if (n.isEmpty()) n.add(x.group(1).trim());
			n.remove(x.group(2).trim()); // renamed back: her latest use of a name counts
			n.add(x.group(2).trim());
		}
		if (names.isEmpty()) return false;
		Map<String, String> shipOfName = new LinkedHashMap<String, String>(); // a name -> the one ship that had it
		java.util.Set<String> shared = new java.util.HashSet<String>();
		for (Map.Entry<String, List<String>> e : names.entrySet()) for (String n : e.getValue()) { if (shipOfName.containsKey(n) && !shipOfName.get(n).equals(e.getKey())) shared.add(n); shipOfName.put(n, e.getKey()); }
		for (Ship s : v.all()) if (shipOfName.containsKey(s.name) && !shipOfName.get(s.name).equals(s.id)) shared.add(s.name);
		boolean changed = false;
		for (Member m : members) {
			List<String> now = new ArrayList<String>();
			for (String entry : m.served) {
				String id = shared.contains(shipOf(entry)) ? null : shipOfName.get(shipOf(entry));
				if (id != null) {
					List<String> n = names.get(id);
					String latest = n.get(n.size() - 1);
					java.util.LinkedHashSet<String> before = new java.util.LinkedHashSet<String>();
					for (String f : formerNames(entry)) if (!n.contains(f)) before.add(f);
					before.addAll(n.subList(0, n.size() - 1));
					before.remove(latest);
					entry = joinNames(latest, before);
				}
				if (!now.isEmpty() && shipOf(now.get(now.size() - 1)).equals(shipOf(entry))) { // the same ship twice in a row: once, with all her names
					java.util.LinkedHashSet<String> f = new java.util.LinkedHashSet<String>(formerNames(now.remove(now.size() - 1)));
					f.addAll(formerNames(entry));
					entry = joinNames(shipOf(entry), f);
				}
				now.add(entry);
			}
			if (!now.equals(m.served)) { m.served.clear(); m.served.addAll(now); changed = true; }
			for (List<String> where : m.with.values()) { // who they served with: the ship under her name now
				List<String> named = new ArrayList<String>();
				for (String sh : where) {
					String id = shared.contains(sh) ? null : shipOfName.get(sh);
					String to = id == null ? sh : names.get(id).get(names.get(id).size() - 1);
					if (!named.contains(to)) named.add(to);
				}
				if (!named.equals(where)) { where.clear(); where.addAll(named); changed = true; }
			}
		}
		return changed;
	}
	private static String joinNames(String now, java.util.Collection<String> before) {
		StringBuilder sb = new StringBuilder(now);
		for (String f : before) sb.append('\t').append(f);
		return sb.toString();
	}
	/**
	 * Each ship's crew given the ids her order says (7.25): what the last look found aboard her while her save's list
	 * ({@link CrewTags}) is the one it saw, else that list. FTL only takes crew out and adds them at the end, so her crew
	 * now are that order with some gone and newcomers after; they are lined up against it without crossing, each pair
	 * only where their record allows it ({@link #score}), the closest fit overall. Twins who both gained kills keep
	 * their own ids. Anyone left over is matched as before, by looks; so is anyone two places would claim.
	 */
	private static void lineUp(List<Found> found, Map<String, List<Integer>> tags, Properties aboardWas, List<Member> open) {
		Map<Integer, Member> byId = new HashMap<Integer, Member>();
		for (Member m : open) byId.put(m.id, m);
		Set<Integer> held = new HashSet<Integer>(); // the Cargo Hold's file says who its crew are: never claimed for a ship
		for (Found x : found) if (x.place.equals("hold") && x.id >= 0) held.add(x.id);
		for (Map.Entry<String, List<Integer>> e : tags.entrySet()) {
			List<Found> xs = new ArrayList<Found>();
			for (Found x : found) if (x.place.equals(e.getKey())) xs.add(x);
			String k = ABOARD + e.getKey().substring("ship:".length());
			List<Integer> order = joinIds(e.getValue()).equals(aboardWas.getProperty(k + ".tags")) ? ids(aboardWas.getProperty(k)) : e.getValue();
			order.removeAll(held);
			lineUp(xs, order, byId);
		}
		Map<Integer, Integer> claims = new HashMap<Integer, Integer>();
		for (Found x : found) if (x.id >= 0) claims.put(x.id, claims.containsKey(x.id) ? claims.get(x.id) + 1 : 1);
		for (Found x : found) if (x.id >= 0 && claims.get(x.id) > 1 && !x.place.equals("hold")) x.id = -1;
	}
	/** One ship's crew, in her order, lined up against the ids expected there (see above). */
	private static void lineUp(List<Found> xs, List<Integer> order, Map<Integer, Member> byId) {
		int n = xs.size(), k = order.size();
		int[][] best = new int[n + 1][k + 1];
		for (int i = 1; i <= n; i++) for (int j = 1; j <= k; j++) {
			int w = fit(xs.get(i - 1), byId.get(order.get(j - 1)));
			best[i][j] = Math.max(Math.max(best[i - 1][j], best[i][j - 1]), w > 0 ? best[i - 1][j - 1] + w : 0);
		}
		for (int i = n, j = k; i > 0 && j > 0; ) {
			int w = fit(xs.get(i - 1), byId.get(order.get(j - 1)));
			if (w > 0 && best[i][j] == best[i - 1][j - 1] + w) { xs.get(i - 1).id = order.get(j - 1); i--; j--; }
			else if (best[i][j] == best[i - 1][j]) i--;
			else j--;
		}
	}
	private static int fit(Found x, Member m) { return m == null ? 0 : score(x, m); }
	private static String joinIds(List<Integer> ids) {
		StringBuilder b = new StringBuilder();
		for (int id : ids) b.append(b.length() == 0 ? "" : ",").append(id);
		return b.toString();
	}
	private static List<Integer> ids(String list) {
		List<Integer> out = new ArrayList<Integer>();
		if (list != null) for (String s : list.split(",")) try { if (!s.isEmpty()) out.add(Integer.parseInt(s)); } catch (NumberFormatException e) { /* not an id: skipped */ }
		return out;
	}

	/**
	 * Her crew given their register ids, as a look would line them up (7.25): for the Cargo Bay, so that crew it moves
	 * keep who they are, and her save's list ({@link CrewTags}) is written whole. Those it can't be sure of keep none.
	 */
	public static synchronized void identifyAboard(Vault v, Ship s, SavedGameState gs) {
		if (s == null || s.isStorage() || gs == null || gs.getPlayerShip() == null) return;
		List<Found> xs = new ArrayList<Found>();
		List<CrewState> crew = homeplanet.parser.SaveHelper.getOwnCrew(gs.getPlayerShip());
		for (CrewState c : crew) xs.add(found(c, "ship:" + s.id, ""));
		Hold hold; // the hold's ids are certain: never given to anyone aboard
		try { hold = v.hold(); } catch (IOException e) { hold = null; }
		if (hold == null) return; // unreadable just now: none given, as before 7.25
		for (CrewState c : hold.ownCrew()) { Found x = found(c, "hold", ""); x.id = c.getFhpId(); xs.add(x); }
		List<Member> open = new ArrayList<Member>();
		for (Member m : members(v)) if (m.status == Status.PRESENT || m.status == Status.MISSING) open.add(m);
		Map<String, List<Integer>> tags = new LinkedHashMap<String, List<Integer>>();
		tags.put("ship:" + s.id, CrewTags.ids(gs));
		lineUp(xs, tags, aboard(v), open);
		for (int i = 0; i < crew.size(); i++) if (xs.get(i).id >= 0) crew.get(i).setFhpId(xs.get(i).id);
	}

	/**
	 * Which register entry this crew member is (a crew popup's "Crew Log..."), matched as a look matches them; the
	 * living first. -1 if none.
	 */
	public static synchronized int identify(Vault v, CrewState c) {
		Found x = found(c, "", "");
		int best = -1, bestScore = 0;
		for (Member m : members(v)) {
			int s = score(x, m);
			if (s > 0 && (m.status == Status.PRESENT || m.status == Status.CAPTIVE)) s += 100;
			if (s > bestScore) { bestScore = s; best = m.id; }
		}
		return best;
	}

	// ---- small helpers ----

	/** "the Kestrel", but "The Adjudicator" as she is (never "the The..."). */
	static String the(String ship) { return ship == null ? "" : homeplanet.parser.ShipNames.the(ship); }
	/** "in a Rebel Controlled Sector", "in the Crystal Worlds". */
	static String sectorPhrase(String sector) {
		if (sector.endsWith("Worlds") || sector.toLowerCase().startsWith("the ")) return "in " + the(sector);
		return "in " + homeplanet.model.Words.a(sector);
	}
	private static String join(int[] n) { StringBuilder s = new StringBuilder(); for (int i = 0; i < n.length; i++) s.append(i == 0 ? "" : ",").append(n[i]); return s.toString(); }
	private static String text(File f) {
		if (f == null || !f.isFile()) return "";
		try { return new String(SafeFiles.read(f), StandardCharsets.UTF_8); } catch (IOException e) { return ""; }
	}
}
