package idempiere.quicksift;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Query syntax for the search boxes (one value typed by the user -> one SQL condition).
 *
 * <pre>
 *  a..b   range            a..  from a          ..b  up to b
 *  a,b,c  list (OR, exact items)  !a  not a    =a   exact match
 *  >a >=a <a <=a           comparisons
 *  a*  a?c                 wildcards (text)
 *  ""  !""                 blank / not blank
 *  t  t-7  t+1             today, relative days (dates)
 *  thismonth lastweek ...  periods: yesterday, tomorrow, this/last/next week|month|year, this/last quarter
 * </pre>
 * Dates: DD/MM/YYYY, DD/MM/YY, YYYY-MM-DD, or t / today with +-days.
 * A date range always includes the whole last day. All values are escaped.
 */
public final class FilterSyntax {

	public enum Kind { TEXT, NUMBER, DATE, YESNO }

	private FilterSyntax() {}

	public static final String HELP =
		"a..b range | a,b list (exact) | !a not | >a <a | a* wildcard | =a exact | \"\" blank | t, t-7 = today, 7 days ago | thismonth, lastmonth, thisweek, thisyear ...";

	/** @return SQL condition, or null when nothing usable was typed */
	public static String build(Kind kind, String expr, String value, LocalDate today) {
		if (value == null) return null;
		List<String> ors = new ArrayList<>();
		List<String> items = split(value);
		boolean list = items.stream().filter(x -> !x.trim().isEmpty()).count() > 1;
		for (String raw : items) {
			String p = raw.trim();
			if (p.isEmpty()) continue;
			String c = part(kind, expr, p, today, list);
			if (c != null) ors.add(c);
		}
		if (ors.isEmpty()) return null;
		if (ors.size() == 1) return ors.get(0);
		return "(" + String.join(" OR ", ors) + ")";
	}

	/** Splits on commas outside double quotes. */
	static List<String> split(String v) {
		List<String> out = new ArrayList<>();
		StringBuilder cur = new StringBuilder();
		boolean q = false;
		for (char ch : v.toCharArray()) {
			if (ch == '"') q = !q;
			if (ch == ',' && !q) { out.add(cur.toString()); cur.setLength(0); }
			else cur.append(ch);
		}
		out.add(cur.toString());
		return out;
	}

	private static String part(Kind kind, String expr, String p, LocalDate today, boolean list) {
		boolean not = false;
		if (p.startsWith("!")) { not = true; p = p.substring(1).trim(); }
		String c;
		if (p.isEmpty()) return null; // a lone "!" means nothing
		boolean blankCheck = false;
		if (p.equals("\"\"")) {
			blankCheck = true;
			c = blank(kind, expr);
		} else if (kind == Kind.YESNO) {
			c = yesNo(expr, p);
		} else if (p.contains("..")) {
			int i = p.indexOf("..");
			c = range(kind, expr, p.substring(0, i).trim(), p.substring(i + 2).trim(), today);
		} else if (p.startsWith(">=") || p.startsWith("<=")) {
			c = compare(kind, expr, p.substring(0, 2), p.substring(2).trim(), today);
		} else if (p.startsWith(">") || p.startsWith("<")) {
			c = compare(kind, expr, p.substring(0, 1), p.substring(1).trim(), today);
		} else if (p.startsWith("=")) {
			c = equal(kind, expr, unquote(p.substring(1).trim()), today);
		} else if (kind == Kind.TEXT && (p.indexOf('*') >= 0 || p.indexOf('?') >= 0)) {
			String pat = unquote(p).replace("*", "%").replace("?", "_");
			c = "UPPER(" + expr + ") LIKE UPPER(" + q(pat) + ")";
		} else if (list) {
			c = equal(kind, expr, unquote(p), today); // list items match exactly (AX style)
		} else {
			c = plain(kind, expr, unquote(p), today);
		}
		if (c == null) return null;
		if (!not) return c;
		// "not x" keeps rows where the column is empty (SQL NOT would drop NULLs)
		return blankCheck ? "NOT (" + c + ")" : "(NOT (" + c + ") OR " + expr + " IS NULL)";
	}

	private static String unquote(String s) {
		if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) return s.substring(1, s.length() - 1);
		return s;
	}

	private static String blank(Kind kind, String expr) {
		if (kind == Kind.TEXT) return "(" + expr + " IS NULL OR " + expr + "='')";
		return expr + " IS NULL";
	}

	private static String yesNo(String expr, String p) {
		String v = p.toLowerCase();
		if (v.equals("y") || v.equals("yes") || v.equals("true") || v.equals("1") || v.equals("ya")) return expr + "='Y'";
		if (v.equals("n") || v.equals("no") || v.equals("false") || v.equals("0") || v.equals("tidak")) return expr + "='N'";
		return null;
	}

	/** Default: text contains, number equals, date = that day (or partial text like 12/2026). */
	private static String plain(Kind kind, String expr, String v, LocalDate today) {
		switch (kind) {
			case NUMBER: {
				BigDecimal n = num(v);
				return n == null ? null : expr + "=" + n.toPlainString();
			}
			case DATE: {
				LocalDate[] b = bounds(v, today);
				if (b != null) return span(expr, b[0], b[1]);
				if (!v.matches("[0-9/\\-.]+")) return null;
				return "TO_CHAR(" + expr + ",'DD/MM/YYYY') LIKE " + q("%" + v + "%");
			}
			default:
				return "UPPER(" + expr + ") LIKE UPPER(" + q("%" + v + "%") + ")";
		}
	}

	private static String equal(Kind kind, String expr, String v, LocalDate today) {
		switch (kind) {
			case NUMBER: return plain(kind, expr, v, today);
			case DATE: {
				LocalDate[] b = bounds(v, today);
				return b == null ? null : span(expr, b[0], b[1]);
			}
			default: return "UPPER(" + expr + ")=UPPER(" + q(v) + ")";
		}
	}

	private static String range(Kind kind, String expr, String a, String b, LocalDate today) {
		a = unquote(a);
		b = unquote(b);
		if (a.isEmpty() && b.isEmpty()) return null;
		String lo = a.isEmpty() ? null : compare(kind, expr, ">=", a, today);
		String hi = b.isEmpty() ? null : compare(kind, expr, "<=", b, today);
		if ((!a.isEmpty() && lo == null) || (!b.isEmpty() && hi == null)) return null;
		if (lo == null) return hi;
		if (hi == null) return lo;
		return "(" + lo + " AND " + hi + ")";
	}

	private static String compare(Kind kind, String expr, String op, String v, LocalDate today) {
		v = unquote(v);
		if (v.isEmpty()) return null;
		switch (kind) {
			case NUMBER: {
				BigDecimal n = num(v);
				return n == null ? null : expr + op + n.toPlainString();
			}
			case DATE: {
				LocalDate[] b = bounds(v, today);
				if (b == null) return null;
				// timestamps: compare against day boundaries so the whole day / period counts
				switch (op) {
					case ">": return expr + ">=" + toDate(b[1].plusDays(1));
					case ">=": return expr + ">=" + toDate(b[0]);
					case "<": return expr + "<" + toDate(b[0]);
					default: return expr + "<" + toDate(b[1].plusDays(1)); // <=
				}
			}
			default:
				return "UPPER(" + expr + ")" + op + "UPPER(" + q(v) + ")";
		}
	}

	private static String span(String expr, LocalDate from, LocalDate to) {
		return "(" + expr + ">=" + toDate(from) + " AND " + expr + "<" + toDate(to.plusDays(1)) + ")";
	}

	/**
	 * First and last day of a date or period keyword:
	 * a date, t / today (+-n), yesterday, tomorrow, thisweek, lastweek, nextweek,
	 * thismonth, lastmonth, nextmonth, thisquarter, lastquarter, thisyear, lastyear, nextyear.
	 * Weeks start on Monday.
	 */
	static LocalDate[] bounds(String v, LocalDate today) {
		String k = v.trim().toLowerCase().replace(" ", "");
		LocalDate monday = today.minusDays(today.getDayOfWeek().getValue() - 1);
		LocalDate month = today.withDayOfMonth(1);
		LocalDate quarter = month.withMonth(((today.getMonthValue() - 1) / 3) * 3 + 1);
		LocalDate year = today.withDayOfYear(1);
		switch (k) {
			case "yesterday": return one(today.minusDays(1));
			case "tomorrow": return one(today.plusDays(1));
			case "thisweek": return new LocalDate[] {monday, monday.plusDays(6)};
			case "lastweek": return new LocalDate[] {monday.minusWeeks(1), monday.minusDays(1)};
			case "nextweek": return new LocalDate[] {monday.plusWeeks(1), monday.plusDays(13)};
			case "thismonth": return new LocalDate[] {month, month.plusMonths(1).minusDays(1)};
			case "lastmonth": return new LocalDate[] {month.minusMonths(1), month.minusDays(1)};
			case "nextmonth": return new LocalDate[] {month.plusMonths(1), month.plusMonths(2).minusDays(1)};
			case "thisquarter": return new LocalDate[] {quarter, quarter.plusMonths(3).minusDays(1)};
			case "lastquarter": return new LocalDate[] {quarter.minusMonths(3), quarter.minusDays(1)};
			case "thisyear": return new LocalDate[] {year, year.plusYears(1).minusDays(1)};
			case "lastyear": return new LocalDate[] {year.minusYears(1), year.minusDays(1)};
			case "nextyear": return new LocalDate[] {year.plusYears(1), year.plusYears(2).minusDays(1)};
			default: {
				LocalDate d = date(v, today);
				return d == null ? null : one(d);
			}
		}
	}

	private static LocalDate[] one(LocalDate d) {
		return new LocalDate[] {d, d};
	}

	private static String toDate(LocalDate d) {
		return "TO_DATE('" + d.format(DateTimeFormatter.ISO_LOCAL_DATE) + "','YYYY-MM-DD')";
	}

	private static String q(String s) {
		return "'" + s.replace("'", "''") + "'";
	}

	static BigDecimal num(String v) {
		try {
			return new BigDecimal(v.replace(" ", ""));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static final Pattern REL = Pattern.compile("(?i)(t|today)\\s*([+-])\\s*(\\d{1,4})");
	private static final Pattern DMY = Pattern.compile("(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{2}|\\d{4})");
	private static final Pattern YMD = Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})");

	/** DD/MM/YYYY, DD/MM/YY, YYYY-MM-DD, t / today, t-7, t+1. */
	static LocalDate date(String v, LocalDate today) {
		String s = v.trim();
		if (s.equalsIgnoreCase("t") || s.equalsIgnoreCase("today")) return today;
		try {
			Matcher m = REL.matcher(s);
			if (m.matches()) {
				int n = Integer.parseInt(m.group(3));
				return m.group(2).equals("+") ? today.plusDays(n) : today.minusDays(n);
			}
			m = YMD.matcher(s);
			if (m.matches()) return LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
			m = DMY.matcher(s);
			if (m.matches()) {
				int y = Integer.parseInt(m.group(3));
				if (y < 100) y += 2000;
				return LocalDate.of(y, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
			}
		} catch (RuntimeException e) {
			return null; // e.g. 31/02/2026
		}
		return null;
	}
}
