import java.io.*; import java.util.Random; import net.blerf.ftl.parser.*; import net.blerf.ftl.parser.SavedGameParser.*; import net.blerf.ftl.constants.Difficulty;
/** A ship whose blueprint has no shields room (7.14, Captain; FTL's own ZOLTAN_PEACE, or a design): her save has no shields block, as FTL writes it, and reads back whole. args: gamedir, world saves, work */
public class ShieldT {
 public static void main(String[] a) throws Exception {
  File saves = new File(a[2], "saves"); Setup.copyTree(new File(a[1]), saves);
  homeplanet.vault.Vault v = Setup.open(new File(a[0]), saves); v.storage(); v.takeStock();
  DataManager dm = DataManager.get();
  for (String bp : new String[] {"ZOLTAN_PEACE", "PLAYER_SHIP_HARD"}) {
   SavedGameState gs = homeplanet.parser.Commission.build(bp, "Test " + bp, Difficulty.NORMAL, new Random(1));
   ByteArrayOutputStream out = new ByteArrayOutputStream();
   new SavedGameParser().writeSavedGame(out, gs);
   SavedGameState back = new SavedGameParser().readSavedGame(new ByteArrayInputStream(out.toByteArray()));
   boolean shields = dm.getShip(bp).getSystemList().getShieldRoom() != null;
   ByteArrayOutputStream again = new ByteArrayOutputStream();
   new SavedGameParser().writeSavedGame(again, back);
   Setup.chk(bp + (shields ? " (shields)" : " (no shields room)") + ": written, read back whole, the same bytes again (" + out.size() + ")", java.util.Arrays.equals(out.toByteArray(), again.toByteArray()));
   Setup.chk(bp + ": the shields block " + (shields ? "kept" : "left out"), (back.getPlayerShip().getExtendedSystemInfo(ShieldsInfo.class) != null) == shields);
  }
  Setup.done();
 }
}
