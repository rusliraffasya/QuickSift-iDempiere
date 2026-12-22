# QuickSift for iDempiere

**Find any record in seconds, right from the grid.**
QuickSift adds a per-column search row to every window grid and a **Quick Find** toolbar button.
Works on iDempiere 11 – 13, with or without the Chromify theme plugin.

## Grid search row
- A row of **"Search..."** boxes right below the column headers of every window grid (header and detail tabs).
- Type and press Enter (or leave the box). The search runs against the database, so it covers all records,
  not just the visible page. Several boxes are combined with AND.
- Text: contains (case-insensitive). Lookups (Business Partner, Product, ...): matched on the displayed name.
  Numbers: equals. Dates: DD/MM/YYYY, partial input allowed (e.g. `12/2026`).
  Yes/No: `yes`/`y`/`1` or `no`/`n`/`0` (other words are ignored for yes/no columns).
- The ✕ button in the first column clears all filters.

## Quick Find toolbar button
A button (list + magnifier icon) at the end of every window toolbar. It opens a small dialog that
**filters the active tab** - no result list, the filter goes straight to the window.
- **Search in**: *All columns* or any single column of the tab.
- Type a value and press **Enter** (or click **Find**).
- *All columns* = a record matches when any column contains the value.
- A single column also fills that column's box in the grid search row, so both stay in sync.
- **Clear Filters** removes every filter of the tab.

## Your window stays your window
Filters are added on top of the window's own state: the tab where clause, the active Find / zoom /
default query and the "only current rows" mode. Clearing the filters returns to exactly that state.
Role access always applies.

## Install
1. Open `http://SERVER:8080/osgi/system/console/bundles`.
2. **Install/Update...**, tick **Start Bundle**, choose `idempiere.quicksift_1.0.0.jar`, **Install or Update**.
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

Turn the Quick Find button off by deactivating the `QuickFind` record in the **Toolbar Button** window
(or restrict it per role in Role > Toolbar Access). Changes show after Cache Reset or a new login.

## How it works
A standard OSGi bundle (hot-deployable, no fragment, no core changes). A ZK `UiLifeCycle` listener adds the
search row (a ZK `Auxhead`) once `GridView` has built its columns; filters use `MQuery` and the tab's own query.
The button is a standard iDempiere toolbar action (`IAction` + `AD_ToolBarButton`).

## License
GPL-2.0.
