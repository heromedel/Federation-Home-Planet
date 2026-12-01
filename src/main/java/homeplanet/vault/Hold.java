package homeplanet.vault;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

import homeplanet.core.SafeFiles;
import homeplanet.parser.Parts;
import homeplanet.parser.SaveHelper;
import homeplanet.parser.XmlText;
import net.blerf.ftl.parser.SavedGameParser;
import net.blerf.ftl.parser.SavedGameParser.CrewState;
import net.blerf.ftl.parser.SavedGameParser.CrewType;
import net.blerf.ftl.parser.SavedGameParser.DroneState;
import net.blerf.ftl.parser.SavedGameParser.SavedGameState;
import net.blerf.ftl.parser.SavedGameParser.ShipState;
import net.blerf.ftl.parser.SavedGameParser.WeaponState;

/**
 * The Cargo Hold (7.24): what the station keeps in store for the whole fleet. Not a ship: no rooms, no systems, no
 * player ship. Supplies by count, weapons, drones, augments and other cargo by name, and the crew waiting there.
 * Kept in cargohold/cargohold.xml (5.84), the station's own format, which may hold whatever the station needs (a crew
 * member's register id, 7.20).
 *
 * Crew stay FTL's own CrewState: who they are (looks, skills, record) is the game's, and they go aboard real ships
 * unchanged. Where they would stand doesn't matter here; a ship they go aboard places them.
 *
 * The one place the hold is shaped like a ship is {@link #asShip()} and {@link #of(SavedGameState)}: the Cargo Bay and
 * Long Range Comm. move things ship to ship, so there the hold stands in as a pretend ship while the screen is open,
 * and goes back to being a hold when it's saved. Nothing else should need it.
 */
public final class Hold {
	/** The name the hold carries in the log and in its file (the pretend ship's, before 7.24). */
	public static final String NAME = "Spacedock Storage";

	public String name = NAME;
	/** Advanced Edition items allowed (the pretend ship's DLC flag, kept so the Cargo Bay's checks read the same). */
	public boolean dlc = true;
	/** FTL's save format the crew members' bytes are kept in. */
	int crewFormat = SaveHelper.STORAGE_FILE_FORMAT;

	public int scrap, fuel, missiles, droneParts;
	public final List<String> weapons = new ArrayList<String>();
	public final List<Drone> drones = new ArrayList<Drone>();
	public final List<String> augments = new ArrayList<String>();
	/** Anything else, by id (a ship's cargo that isn't a weapon, drone or augment the game data knows). */
	public final List<String> cargo = new ArrayList<String>();
	public final List<CrewState> crew = new ArrayList<CrewState>();

	/** A stored drone: which, and how worn. */
	public static final class Drone {
		public final String id;
		public int health;
		public Drone(String id, int health) { this.id = id; this.health = health; }
	}

	// ---- putting things in (rewards, purchases, finds, a scrapped ship's stock) ----

	/** Adds n of a supply ("fuel", "missiles" or "parts", as {@link Parts} names them); false (nothing added) for any other kind. */
	public boolean addSupply(String kind, int n) {
		if (Parts.FUEL.equals(kind)) fuel += n;
		else if (Parts.MISSILES.equals(kind)) missiles += n;
		else if (Parts.DRONE_PARTS.equals(kind)) droneParts += n;
		else return false;
		return true;
	}
	/** Adds a weapon, drone or augment by id; false (nothing added) if the game data doesn't know it. */
	public boolean addItem(String id) {
		if (homeplanet.model.Items.isWeapon(id)) weapons.add(id);
		else if (homeplanet.model.Items.isDrone(id)) drones.add(new Drone(id, SaveHelper.newIdleDrone(id).getHealth()));
		else if (homeplanet.model.Items.isAugment(id)) augments.add(id);
		else return false;
		return true;
	}
	/** The crew who are the fleet's own (as a ship's are counted: not a boarding drone, not someone else's). */
	public List<CrewState> ownCrew() {
		List<CrewState> out = new ArrayList<CrewState>();
		for (CrewState c : crew) if (SaveHelper.isOwnCrew(c)) out.add(c);
		return out;
	}
	/** A crew member comes to the hold. */
	public void takeIn(CrewState c) { crew.add(c); }
	/** Takes scrap, or throws with how much there is. */
	public void pay(int amount) throws IOException {
		if (scrap < amount) throw new IOException("The Cargo Hold has " + scrap + " scrap; " + amount + " is needed");
		scrap -= amount;
	}
	/** Weapons, drones, augments and cargo by id, in that order (what the hold's gear is worth, in one list). */
	public List<String> items() {
		List<String> out = new ArrayList<String>(weapons);
		for (Drone d : drones) out.add(d.id);
		out.addAll(augments);
		for (String c : cargo) if (!SaveHelper.overCapacity(c)) out.add(c); // as a ship's are counted
		return out;
	}

	// ---- the border: a pretend ship for the screens that move things ship to ship ----

	/**
	 * The hold as a ship's save, for the Cargo Bay and Long Range Comm.: a Kestrel no one flies, holding these supplies,
	 * items and crew (the crew members themselves, so what the screen does to them shows here too). Read it back with
	 * {@link #of(SavedGameState)}.
	 */
	public SavedGameState asShip() {
		SavedGameState gs = SaveHelper.createStorageSave(name, dlc);
		ShipState s = gs.getPlayerShip();
		s.setScrapAmt(scrap);
		s.setFuelAmt(fuel);
		s.setMissilesAmt(missiles);
		s.setDronePartsAmt(droneParts);
		for (String w : weapons) s.getWeaponList().add(SaveHelper.newIdleWeapon(w));
		for (Drone d : drones) { DroneState ds = SaveHelper.newIdleDrone(d.id); ds.setHealth(d.health); s.getDroneList().add(ds); }
		s.getAugmentIdList().addAll(augments);
		if (gs.getCargoIdList() != null) gs.getCargoIdList().addAll(cargo);
		s.getCrewList().addAll(crew);
		return gs;
	}
	/** What a pretend ship from {@link #asShip()} holds now, as a hold again. */
	public static Hold of(SavedGameState gs) {
		Hold h = new Hold();
		ShipState s = gs.getPlayerShip();
		h.name = gs.getPlayerShipName() == null || gs.getPlayerShipName().isEmpty() ? NAME : gs.getPlayerShipName();
		h.dlc = gs.isDLCEnabled();
		h.crewFormat = gs.getFileFormat();
		h.scrap = s.getScrapAmt();
		h.fuel = s.getFuelAmt();
		h.missiles = s.getMissilesAmt();
		h.droneParts = s.getDronePartsAmt();
		for (WeaponState w : s.getWeaponList()) h.weapons.add(w.getWeaponId());
		for (DroneState d : s.getDroneList()) h.drones.add(new Drone(d.getDroneId(), d.getHealth()));
		h.augments.addAll(s.getAugmentIdList());
		if (gs.getCargoIdList() != null) h.cargo.addAll(gs.getCargoIdList());
		h.crew.addAll(s.getCrewList());
		return h;
	}

	// ---- the file: cargohold.xml ----

	public static final String ROOT = "cargohold";
	static final int VERSION = 1;

	/** Is this file the hold's xml (not a save)? */
	public static boolean isHold(byte[] b) {
		String head = new String(b, 0, Math.min(b.length, 400), StandardCharsets.UTF_8);
		return head.startsWith("<?xml") && head.contains("<" + ROOT);
	}
	public static boolean isHold(File f) {
		try { return f.isFile() && isHold(SafeFiles.read(f)); } catch (IOException e) { return false; }
	}

	public static Hold read(File f) throws IOException { return read(SafeFiles.read(f)); }
	public static Hold read(byte[] bytes) throws IOException {
		Element root;
		try {
			root = XmlText.parse(bytes);
		} catch (IOException e) {
			throw new IOException("The Cargo Hold's file could not be read (" + e.getMessage() + "): put back a copy from its versions folder, or send it with a bug report", e);
		}
		if (!ROOT.equals(root.getTagName())) throw new IOException("The Cargo Hold's file holds <" + root.getTagName() + ">, not <" + ROOT + ">");
		Hold h = new Hold();
		String name = root.getAttribute("name");
		if (!name.isEmpty()) h.name = name;
		h.dlc = !"false".equals(root.getAttribute("dlc"));
		h.crewFormat = num(root.getAttribute("format"), h.crewFormat);
		SavedGameParser p = new SavedGameParser();
		for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			String tag = e.getTagName(), id = e.getAttribute("id");
			if (tag.equals("scrap")) h.scrap = num(e.getTextContent(), 0);
			else if (tag.equals("fuel")) h.fuel = num(e.getTextContent(), 0);
			else if (tag.equals("missiles")) h.missiles = num(e.getTextContent(), 0);
			else if (tag.equals("droneParts")) h.droneParts = num(e.getTextContent(), 0);
			else if (tag.equals("weapon") && !id.isEmpty()) h.weapons.add(id);
			else if (tag.equals("drone") && !id.isEmpty()) h.drones.add(new Drone(id, num(e.getAttribute("health"), SaveHelper.newIdleDrone(id).getHealth())));
			else if (tag.equals("augment") && !id.isEmpty()) h.augments.add(id);
			else if (tag.equals("cargo") && !id.isEmpty()) h.cargo.add(id);
			else if (tag.equals("crew")) h.crew.add(crew(p, e, h.crewFormat));
		}
		return h;
	}

	public byte[] toBytes() throws IOException {
		StringBuilder b = new StringBuilder();
		b.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\r\n");
		b.append("<!-- What the Cargo Hold holds. Federation Home Planet rewrites this file; edit it by hand only when the station is closed. -->\r\n");
		b.append('<').append(ROOT).append(" version=\"").append(VERSION).append("\" name=\"").append(XmlText.attr(name))
			.append("\" dlc=\"").append(dlc).append("\" format=\"").append(crewFormat).append("\">\r\n");
		b.append("\t<scrap>").append(scrap).append("</scrap>\r\n");
		b.append("\t<fuel>").append(fuel).append("</fuel>\r\n");
		b.append("\t<missiles>").append(missiles).append("</missiles>\r\n");
		b.append("\t<droneParts>").append(droneParts).append("</droneParts>\r\n");
		for (String w : weapons) b.append("\t<weapon id=\"").append(XmlText.attr(w)).append("\"/>\r\n");
		for (Drone d : drones) b.append("\t<drone id=\"").append(XmlText.attr(d.id)).append("\" health=\"").append(d.health).append("\"/>\r\n");
		for (String a : augments) b.append("\t<augment id=\"").append(XmlText.attr(a)).append("\"/>\r\n");
		for (String c : cargo) b.append("\t<cargo id=\"").append(XmlText.attr(c)).append("\"/>\r\n");
		SavedGameParser p = new SavedGameParser();
		for (CrewState c : crew) {
			ByteArrayOutputStream raw = new ByteArrayOutputStream();
			p.writeCrewMember(raw, c, crewFormat);
			b.append("\t<crew name=\"").append(XmlText.attr(c.getName())).append("\" race=\"").append(XmlText.attr(c.getRace().getId()))
				.append(c.getFhpId() >= 0 ? "\" id=\"" + c.getFhpId() : "") // the crew register's id (7.20): who this is, beyond name and looks
				.append("\" sex=\"").append(c.isMale() ? "male" : "female").append("\" health=\"").append(c.getHealth())
				.append("\" pilot=\"").append(c.getPilotSkill()).append("\" engines=\"").append(c.getEngineSkill()).append("\" shields=\"").append(c.getShieldSkill())
				.append("\" weapons=\"").append(c.getWeaponSkill()).append("\" repair=\"").append(c.getRepairSkill()).append("\" combat=\"").append(c.getCombatSkill())
				.append("\" repairs=\"").append(c.getRepairs()).append("\" kills=\"").append(c.getCombatKills()).append("\" evasions=\"").append(c.getPilotedEvasions())
				.append("\" jumps=\"").append(c.getJumpsSurvived()).append("\" masteries=\"").append(c.getSkillMasteriesEarned()).append("\">\r\n");
			b.append("\t\t<ftl>").append(Base64.getEncoder().encodeToString(raw.toByteArray())).append("</ftl>\r\n");
			b.append("\t</crew>\r\n");
		}
		b.append("</").append(ROOT).append(">\r\n");
		return b.toString().getBytes(StandardCharsets.UTF_8);
	}

	/** A crew member: FTL's bytes for her if they are there, then what the file names, which wins. */
	private static CrewState crew(SavedGameParser p, Element e, int format) throws IOException {
		CrewState c = null;
		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && ((Element) n).getTagName().equals("ftl")) {
				try { c = p.readCrewMember(new ByteArrayInputStream(Base64.getDecoder().decode(n.getTextContent().trim())), format); }
				catch (Exception x) { throw new IOException("The Cargo Hold's crew member " + e.getAttribute("name") + " could not be read: " + x.getMessage(), x); }
			}
		}
		if (c == null) { c = new CrewState(); c.setPlayerControlled(true); c.setHealth(100); }
		if (e.hasAttribute("name")) c.setName(e.getAttribute("name"));
		c.setFhpId(num(e.getAttribute("id"), -1)); // none in a file from before 7.20: the register gives one at its next look
		CrewType race = CrewType.findById(e.getAttribute("race"));
		if (race != null) c.setRace(race);
		if (e.hasAttribute("sex")) c.setMale(!"female".equals(e.getAttribute("sex")));
		c.setHealth(num(e.getAttribute("health"), c.getHealth()));
		c.setPilotSkill(num(e.getAttribute("pilot"), c.getPilotSkill()));
		c.setEngineSkill(num(e.getAttribute("engines"), c.getEngineSkill()));
		c.setShieldSkill(num(e.getAttribute("shields"), c.getShieldSkill()));
		c.setWeaponSkill(num(e.getAttribute("weapons"), c.getWeaponSkill()));
		c.setRepairSkill(num(e.getAttribute("repair"), c.getRepairSkill()));
		c.setCombatSkill(num(e.getAttribute("combat"), c.getCombatSkill()));
		c.setRepairs(num(e.getAttribute("repairs"), c.getRepairs()));
		c.setCombatKills(num(e.getAttribute("kills"), c.getCombatKills()));
		c.setPilotedEvasions(num(e.getAttribute("evasions"), c.getPilotedEvasions()));
		c.setJumpsSurvived(num(e.getAttribute("jumps"), c.getJumpsSurvived()));
		c.setSkillMasteriesEarned(num(e.getAttribute("masteries"), c.getSkillMasteriesEarned()));
		return c;
	}
	private static int num(String s, int otherwise) {
		try { return s == null || s.trim().isEmpty() ? otherwise : Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return otherwise; }
	}
}
