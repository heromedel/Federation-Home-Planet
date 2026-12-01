import java.io.*; import java.util.*; import net.blerf.ftl.parser.SavedGameParser.*; import homeplanet.core.*; import homeplanet.parser.*; import homeplanet.vault.*;
/**
 * Crew known by id aboard ships (7.24, Plan AW): the ids a ship's save lists (CrewTags), the Cargo Bay keeping them
 * as it moves crew, and the register lining her crew up against her order while FTL flies her, the station open or
 * closed: twins who both gained kills keep their own ids, the dead are told from the living, newcomers are new.
 * args: gamedir, world saves (from WorldT), work
 */
public class TagT { public static void main(String[] a) throws Exception {
 File game = new File(a[0]), work = new File(a[2]); SafeFiles.deleteTree(work);
 File saves = new File(work, "saves"); Setup.copyTree(new File(a[1]), saves);
 HomePlanet.immersiveMode = false; HomePlanet.leaveImmersive(); HomePlanet.expeditionType = 2;
 Vault v = Setup.open(game, saves); v.storage(); v.takeStock();
 Ship s = v.docked().get(0);

 // A: identical twins in the Cargo Hold, the one with more kills first (so the lower id), each given an id
 Vault.HoldCopy h = v.readHold(); h.hold.crew.clear();
 CrewState tb = twin(5), ta = twin(3);
 h.hold.takeIn(tb); h.hold.takeIn(ta);
 v.begin().put(h.hold, h.hash).commit(); v.takeStock();
 List<CrewState> held = v.hold().ownCrew();
 int idB = held.get(0).getFhpId(), idA = held.get(1).getFhpId();
 Setup.chk("A: twins in the hold, alike to the last detail but their kills, each with an id (" + idB + ", " + idA + ")", idA >= 0 && idB >= 0 && idA != idB);

 // B: the Cargo Bay moves them aboard her, the other one first: who's aboard is in her save
 Vault.HoldCopy hc = v.readHold(); Vault.Copy sc = v.readCopy(s);
 CrewRegister.identifyAboard(v, s, sc.save);
 int known = 0; for (CrewState c : SaveHelper.getOwnCrew(sc.save.getPlayerShip())) if (c.getFhpId() >= 0) known++;
 Setup.chk("B: the Cargo Bay knows her crew by id (" + known + " of " + SaveHelper.getOwnCrew(sc.save.getPlayerShip()).size() + ")", known == SaveHelper.getOwnCrew(sc.save.getPlayerShip()).size() && known > 0);
 for (int id : new int[] {idA, idB}) {
  CrewState c = null; for (CrewState x : hc.hold.crew) if (x.getFhpId() == id) c = x;
  hc.hold.crew.remove(c); SaveHelper.placeCrew(sc.save.getPlayerShip(), c, false); sc.save.getPlayerShip().getCrewList().add(c);
 }
 v.begin().put(hc.hold, hc.hash).put(s, sc.save, sc.hash).commit(); v.takeStock();
 s.invalidate();
 List<Integer> tags = CrewTags.ids(s.save()), aboard = new ArrayList<Integer>();
 int n = SaveHelper.getOwnCrew(s.save().getPlayerShip()).size();
 Setup.chk("B: her save lists her whole crew by id, the twins last in the order they came aboard " + tags,
   tags.size() == n && tags.get(n - 2) == idA && tags.get(n - 1) == idB);
 Setup.chk("B: the register has both twins aboard her (" + member(v, idA).where + ")", member(v, idA).where.startsWith("aboard") && member(v, idB).where.startsWith("aboard"));

 // C: FTL flies her and both twins gain kills, past each other's old count: by looks alone either could be either
 v.board(s); v.takeStock();
 fly(v, new Fly() { public void on(ShipState sh) { twins(sh).get(0).setCombatKills(7); twins(sh).get(1).setCombatKills(8); } });
 Setup.chk("C: both gained kills in flight: each keeps their own id (A " + kills(v, idA) + " kills, B " + kills(v, idB) + ")", kills(v, idA) == 7 && kills(v, idB) == 8);

 // D: with the station closed, A dies (the rest move up), B fights on, and a newcomer comes aboard who looks the same
 fly(v, new Fly() { public void on(ShipState sh) {
  List<CrewState> t = twins(sh);
  sh.getCrewList().remove(t.get(0)); t.get(1).setCombatKills(9);
  CrewState nu = twin(0); SaveHelper.placeCrew(sh, nu, false); sh.getCrewList().add(nu);
 } });
 CrewRegister.Member mA = member(v, idA), mB = member(v, idB);
 int newcomers = 0; for (CrewRegister.Member m : CrewRegister.members(v)) if (m.id != idA && m.id != idB && m.status == CrewRegister.Status.PRESENT && m.name.equals(ta.getName())) newcomers++;
 Setup.chk("D: A, gone from her crew, is no longer aboard (" + mA.status + ")", mA.status != CrewRegister.Status.PRESENT);
 Setup.chk("D: B, moved up into A's place, is still B (" + kills(v, idB) + " kills, " + mB.status + ")", mB.status == CrewRegister.Status.PRESENT && kills(v, idB) == 9);
 Setup.chk("D: the newcomer who looks like them is someone new (" + newcomers + ")", newcomers == 1);

 // E: the list goes with her save: kept through FTL's own bytes and a Board, taken off a ship arriving by trade
 v.dock(); v.takeStock(); v.board(s); v.takeStock();
 s.invalidate(); List<Integer> kept = CrewTags.ids(s.save());
 SavedGameState back = HomePlanet.savedGameParser.readSavedGame(new ByteArrayInputStream(SaveHelper.toBytes(s.save())));
 Setup.chk("E: her list survives a Dock and a Board " + kept, !kept.isEmpty() && kept.contains(idB));
 Setup.chk("E: and her save's bytes read back", CrewTags.ids(back).equals(kept));
 SavedGameState traded = HomePlanet.savedGameParser.readSavedGame(new ByteArrayInputStream(ShipMark.strip(SaveHelper.toBytes(s.save()))));
 Setup.chk("E: a ship arriving by trade comes without another station's ids", CrewTags.ids(traded).isEmpty());
 Setup.done();
}
 /** One of a pair of twins: the same volunteer every time (name, race, looks), with these kills. */
 static CrewState twin(int kills) { CrewState c = Commission.volunteer("human", new Random(7)); c.setName("Kletzkin"); c.setCombatKills(kills); c.setFhpId(-1); return c; }
 static List<CrewState> twins(ShipState sh) { List<CrewState> out = new ArrayList<CrewState>(); String name = twin(0).getName(); for (CrewState c : SaveHelper.getOwnCrew(sh)) if (c.getName().equals(name)) out.add(c); return out; }
 interface Fly { void on(ShipState sh) throws Exception; }
 /** As FTL does in flight: her continue.sav rewritten by the game, not the station; then the station's next look. */
 static void fly(Vault v, Fly f) throws Exception {
  File cont = v.fileOf(v.boarded());
  SavedGameState gs = HomePlanet.savedGameParser.readSavedGame(cont);
  f.on(gs.getPlayerShip());
  FileOutputStream out = new FileOutputStream(cont); out.write(SaveHelper.toBytes(gs)); out.close();
  v.takeStock();
 }
 static CrewRegister.Member member(Vault v, int id) { for (CrewRegister.Member m : CrewRegister.members(v)) if (m.id == id) return m; return null; }
 static int kills(Vault v, int id) { CrewRegister.Member m = member(v, id); CrewState c = m == null ? null : m.crew(); return c == null ? -1 : c.getCombatKills(); }
}
