# QuickSift for iDempiere

> Early release: tested on iDempiere 11 only, not every window and case checked yet. Try it on a test server first.

**Find any record in seconds, right from the grid.**
QuickSift adds a per-column search row to every window grid, a **Quick Find** toolbar button,
AX-style query syntax, filter by selection, saved favorites, totals and keyboard shortcuts.
Works on iDempiere 11 – 13, with or without the Chromify theme plugin.

## Grid search row
- A row of **"Search..."** boxes right below the column headers of every window grid (header and detail tabs).
- Type and press Enter (or leave the box). The search runs against the database, so it covers all records,
  not just the visible page. Several boxes are combined with AND.
- A single value: text *contains* (case-insensitive), numbers *equal*, dates match *that day*
  (or partial text such as `12/2026`). Lookups (Business Partner, Product, ...) are matched on the displayed name.
- Hover a search box to see the query syntax below.
- The ✕ button in the first column clears all filters.

## Query syntax (grid search row and Quick Find)
| Type | Meaning | Example |
|---|---|---|
| `a..b` | range | `01/12/2026..31/12/2026`, `SO-100..SO-200`, `100..500` |
| `a..` / `..b` | from / up to | `01/12/2026..`, `..500` |
| `a,b,c` | list (OR, exact items) | `SO-101,SO-105,SO-110` |
| `!a` | not | `!DR`, `!SO-101` |
| `>a` `>=a` `<a` `<=a` | compare | `>1000`, `<=t` |
| `a*` `a?c` | wildcard (text) | `SO-10*`, `joe*,seed*` |
| `=a` | exact match | `=Joe Block` |
| `""` / `!""` | blank / not blank | |
| `t` `t-7` `t+1` | today, 7 days ago, tomorrow (dates) | `t-30..t` |
| period keywords | whole periods (dates) | `thismonth`, `lastmonth..thismonth`, `>lastweek` |

Period keywords: `yesterday`, `tomorrow`, `thisweek`, `lastweek`, `nextweek`, `thismonth`, `lastmonth`,
`nextmonth`, `thisquarter`, `lastquarter`, `thisyear`, `lastyear`, `nextyear` (weeks start on Monday).
"Not" filters (`!a`) keep rows where the column is empty.

- Dates: `DD/MM/YYYY`, `DD/MM/YY` or `YYYY-MM-DD`. A date range always includes the whole last day.
- Mix freely: `SO-100..SO-110,SO-150` = a range plus one more document.
- Commas separate list items, so type numbers without thousand separators (`1000`, not `1,000`).
- Use quotes for a value that contains a comma: `"Smith, John"`.
- Yes/No columns: `yes`/`y`/`1` or `no`/`n`/`0`.

## Quick Find toolbar button
A button (list + magnifier icon) at the end of every window toolbar. It opens a small dialog that
**filters the active tab** - no result list, the filter goes straight to the window.
- **Search in**: *All columns* or any single column of the tab.
- Type a value and press **Enter** (or click **Find**).
- *All columns* = a record matches when any column contains the value.
- A single column also fills that column's box in the grid search row, so both stay in sync.
- **Clear Filters** removes every filter of the tab.

## Right-click menu (grid view)
Switch to the grid view and right-click any data cell (rows that are not being edited):
- **Filter by selection** - show only records with this exact value (dates, amounts and lookups use the stored value).
- **Exclude selection** - hide records with this value.
- **Filter this column...** - opens the Quick Find dialog with this column already chosen; just type the value.
- **View detail** - only on a filled `_ID` column (Business Partner, Product, ...): opens the referenced record
  in its own window, like the zoom of a lookup field. It is greyed out as "View detail (no access)" when the
  role cannot see the record (client / org / table / record access) or has no access to its window.
- **Copy value** - the cell value.
- **Copy row** - header line + this row.
- **Clear all filters**.

Copies are tab-separated, so they paste straight into Excel cells. Lookups are copied by name, dates in the
user's date format, amounts without thousand separators. If the browser blocks the clipboard
(for example plain http), a box opens with the text selected: press Ctrl+C.
Filter values go into the column's search box, so you can still edit them.
Right-clicking inside a text box keeps the browser menu (copy / paste).

## Saved filters (favorites)
In the Quick Find dialog: **Save as** stores the active filters of the tab under a name; pick one under
**Favorites** and click **Apply** to use it again, or **Delete** it. Favorites are per user and per tab,
stored on the server in `$IDEMPIERE_HOME/quicksift/favorites/<AD_User_ID>.properties`.

## Active-filter badge
The Quick Find button shows the number of active filters (1-9+) of the tab you filtered, and its tooltip says how to clear them.

## Totals
A footer below the grid shows the number of records and the totals (Σ) of amount, quantity and cost price columns.
Totals follow the filters and update after save / delete. Totals are skipped above 20,000 rows.

## Keyboard shortcuts
- **Ctrl+Shift+F** - open Quick Find for the visible window
- **Ctrl+Shift+X** - clear all filters of the active tab

## Your window stays your window
Filters are added on top of the window's own state: the tab where clause, the active Find / zoom /
default query and the "only current rows" mode. Clearing the filters returns to exactly that state.
Role access always applies.

## Install
1. Open `http://SERVER:8080/osgi/system/console/bundles`.
2. **Install/Update...**, tick **Start Bundle**, choose `idempiere.quicksift_1.4.3.jar`, **Install or Update**.
3. Check that the bundle is **Active**, run **Cache Reset** (or restart), then log in again.

The plugin creates the toolbar button (Toolbar Button window, name `QuickFind`) and its tooltip message
on startup. Coming from the earlier "Theme Pack" plugin? Uninstall `id.idempiere.customtheme` first;
QuickSift takes over its Quick Find button record.

## Settings (System Configurator, optional)
| Name | Default | Effect |
|---|---|---|
| QUICKSIFT_GRID_SEARCH | Y | `N` hides the search row |
| QUICKSIFT_DETAIL_TABS | Y | `N` = header tabs only |
| QUICKSIFT_SEARCH_ON_LEAVE | Y | `N` = search on Enter only |
| QUICKSIFT_CONTEXT_MENU | Y | `N` turns off the right-click menu |
| QUICKSIFT_TOTALS | Y | `N` hides the totals footer |
| QUICKSIFT_SHORTCUTS | Y | `N` turns off Ctrl+Shift+F / Ctrl+Shift+X |

Turn the Quick Find button off by deactivating the `QuickFind` record in the **Toolbar Button** window
(or restrict it per role in Role > Toolbar Access). Changes show after Cache Reset or a new login.

## Changes
- 1.4.3: quick search bar above the grid headers removed (Quick Find covers it).
- 1.4.2: "Copy column" removed from the right-click menu.
- 1.4.1: "Copy all rows" removed from the right-click menu.
- 1.4.0: quick search bar on header tabs; Copy value / row / column (with header);
  role check before "View detail".
- 1.3.0: right-click menu gets "Filter this column..." and "View detail".
- 1.2.1: right-click menu reworked (one page-level listener, cells are no longer changed); lighter totals footer.
- 1.2.0: AX query syntax with period keywords, filter by selection, favorites, active-filter badge, totals, shortcuts.

## How it works
A standard OSGi bundle (hot-deployable, no fragment, no core changes). A ZK `UiLifeCycle` listener adds the
search row (a ZK `Auxhead`) once `GridView` has built its columns; filters use `MQuery` and the tab's own query.
The button is a standard iDempiere toolbar action (`IAction` + `AD_ToolBarButton`).

## License
GPL-2.0.
