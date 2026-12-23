package idempiere.quicksift;

import org.compiere.model.MSysConfig;

/** QuickSift settings from the System Configurator (defaults apply when no record exists). */
public final class Settings {

	private Settings() {}

	/** QUICKSIFT_GRID_SEARCH: show the search row below grid column headers. */
	public static boolean gridSearch() { return MSysConfig.getBooleanValue("QUICKSIFT_GRID_SEARCH", true); }

	/** QUICKSIFT_DETAIL_TABS: also on detail tabs (lines). */
	public static boolean detailTabs() { return MSysConfig.getBooleanValue("QUICKSIFT_DETAIL_TABS", true); }

	/** QUICKSIFT_SEARCH_ON_LEAVE: search when leaving a box (otherwise Enter only). */
	public static boolean searchOnLeave() { return MSysConfig.getBooleanValue("QUICKSIFT_SEARCH_ON_LEAVE", true); }

	/** QUICKSIFT_CONTEXT_MENU: right-click a cell to filter by / exclude its value. */
	public static boolean contextMenu() { return MSysConfig.getBooleanValue("QUICKSIFT_CONTEXT_MENU", true); }

	/** QUICKSIFT_TOTALS: record count and amount/quantity totals below the grid. */
	public static boolean totals() { return MSysConfig.getBooleanValue("QUICKSIFT_TOTALS", true); }

	/** QUICKSIFT_SHORTCUTS: Ctrl+Shift+F opens Quick Find, Ctrl+Shift+X clears the filters. */
	public static boolean shortcuts() { return MSysConfig.getBooleanValue("QUICKSIFT_SHORTCUTS", true); }
}
