package homeplanet.core;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;

/**
 * Opening a link (a web page, Steam's link that launches FTL) or a folder the way the system does (7.13). Java's own way
 * can't do it on every Linux desktop: there, the system's own command (xdg-open, which every Linux desktop has; open
 * on a Mac) does it instead.
 *
 * In the Steam Deck's Gaming Mode (7.18) another program's window fills the screen with no close button, so the player is
 * asked first and told the way back; a steam:// link (FTL launched through Steam) isn't asked about: it's the game.
 */
public final class Links {
	private Links() { }

	/** Opens a link in the program the system gives it: the browser for a web page, Steam for a steam:// link. */
	public static void browse(URI uri) throws IOException {
		if (!"steam".equalsIgnoreCase(uri.getScheme()) && !agreed("the web browser")) return;
		if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
			try { Desktop.getDesktop().browse(uri); return; }
			catch (IOException | UnsupportedOperationException e) { if (!systemOpen(uri.toString())) throw new IOException(e.getMessage(), e); return; }
		}
		if (!systemOpen(uri.toString())) throw new IOException("this system has no way to open " + uri.getScheme() + " links");
	}
	/** Opens a folder or file in the program the system gives it (a folder in the file manager). */
	public static void open(File f) throws IOException {
		if (!agreed(f.isDirectory() ? "the file browser" : "a program for this file")) return;
		if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
			try { Desktop.getDesktop().open(f); return; }
			catch (IOException | UnsupportedOperationException e) { if (!systemOpen(f.getAbsolutePath())) throw new IOException(e.getMessage(), e); return; }
		}
		if (!systemOpen(f.getAbsolutePath())) throw new IOException("this system has no way to open " + f.getPath());
	}
	/** Opening it outside the station is fine: anywhere but Gaming Mode, or the player says so there. */
	private static boolean agreed(final String what) {
		if (!FtlDock.gamingMode()) return true;
		Boolean yes = HomePlanet.onEdt(new java.util.concurrent.Callable<Boolean>() { public Boolean call() {
			Object[] options = {"Open", "Cancel"};
			return javax.swing.JOptionPane.showOptionDialog(null,
					"In Gaming Mode it fills the screen and has no close button. To come back: press the Steam button, choose\n"
					+ "Switch Windows, highlight it and press X to close it.",
					"Open " + what + "?", javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE, null, options, options[0]) == 0;
		} });
		return Boolean.TRUE.equals(yes);
	}
	/** The system's own command, outside Windows (where Java's way always works): true if it started. */
	private static boolean systemOpen(String target) {
		String os = System.getProperty("os.name", "");
		if (os.startsWith("Windows")) return false;
		String cmd = os.contains("OS X") || os.startsWith("Mac") ? "open" : "xdg-open";
		try {
			new ProcessBuilder(cmd, target).redirectErrorStream(true).redirectOutput(new File("/dev/null")).start(); // never Windows here
			return true;
		} catch (IOException e) {
			return false;
		}
	}
}
