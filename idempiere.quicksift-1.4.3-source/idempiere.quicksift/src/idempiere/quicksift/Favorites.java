package idempiere.quicksift;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.compiere.util.Ini;

/**
 * Saved filters per user and tab: $IDEMPIERE_HOME/quicksift/favorites/<AD_User_ID>.properties
 * (key = AD_Tab_ID|name, value = Base64 of the filter values). No dictionary changes needed.
 */
public final class Favorites {

	private static final Logger log = Logger.getLogger(Favorites.class.getName());

	private Favorites() {}

	private static File file(int userId) {
		String home = null;
		try { home = Ini.getAdempiereHome(); } catch (Throwable t) { /* ignore */ }
		if (home == null || home.trim().isEmpty()) home = System.getProperty("user.home");
		File dir = new File(new File(home, "quicksift"), "favorites");
		if (!dir.exists()) dir.mkdirs();
		return new File(dir, userId + ".properties");
	}

	private static synchronized Properties load(int userId) {
		Properties p = new Properties();
		File f = file(userId);
		if (f.isFile()) {
			try (InputStream in = new FileInputStream(f)) {
				p.load(in);
			} catch (IOException e) {
				log.log(Level.WARNING, "Could not read " + f, e);
			}
		}
		return p;
	}

	private static synchronized void store(int userId, Properties p) throws IOException {
		try (OutputStream out = new FileOutputStream(file(userId))) {
			p.store(out, "QuickSift favorites");
		}
	}

	/** name -> filter values of one tab, sorted by name. */
	public static Map<String, GridFilter.State> list(int userId, int tabId) {
		Map<String, GridFilter.State> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		String prefix = tabId + "|";
		Properties p = load(userId);
		for (String k : p.stringPropertyNames()) {
			if (!k.startsWith(prefix)) continue;
			GridFilter.State st = decode(p.getProperty(k));
			if (st != null) out.put(k.substring(prefix.length()), st);
		}
		return out;
	}

	public static void save(int userId, int tabId, String name, GridFilter.State st) throws IOException {
		Properties p = load(userId);
		p.setProperty(tabId + "|" + name, encode(st));
		store(userId, p);
	}

	public static void delete(int userId, int tabId, String name) throws IOException {
		Properties p = load(userId);
		p.remove(tabId + "|" + name);
		store(userId, p);
	}

	static String encode(GridFilter.State st) {
		Properties p = new Properties();
		for (Map.Entry<String, String> e : st.cols.entrySet()) p.setProperty("col." + e.getKey(), e.getValue());
		if (st.all != null && !st.all.isEmpty()) p.setProperty("all", st.all);
		StringWriter w = new StringWriter();
		try {
			p.store(w, null);
		} catch (IOException e) {
			return "";
		}
		return Base64.getEncoder().encodeToString(w.toString().getBytes(StandardCharsets.UTF_8));
	}

	static GridFilter.State decode(String s) {
		try {
			Properties p = new Properties();
			p.load(new StringReader(new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8)));
			GridFilter.State st = new GridFilter.State();
			for (String k : p.stringPropertyNames()) {
				if (k.startsWith("col.")) st.cols.put(k.substring(4), p.getProperty(k));
			}
			st.all = p.getProperty("all", "");
			return st;
		} catch (Exception e) {
			return null;
		}
	}
}
