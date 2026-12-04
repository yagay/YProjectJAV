# YProjectJAV

Independent native Android catalogue browser: Kotlin, Jetpack Compose, Material 3. No WebView or player.

## Current implementation
- Native catalogue, search, detail, discovered navigation and pagination.
- Dynamic GET-form controls: select, text, radio and checkbox; preserves named values and repeated keys.
- Local favorites and browsing history, configurable 1–3 columns, copyable diagnostic log.
- Same-origin HTTPS navigation, bounded responses, visible HTTP errors; no challenge bypass.
- Unit tests use synthetic HTML. GitHub Actions builds and tests Debug.

## Important limitations
The search parameter and /movie/ route are documented by publicly available parser examples. The homepage exposes sorting, update ranges, editor ratings, cast, maker, tags and ranking; some controls load dynamically through JavaScript. This initial implementation can only render named HTML controls and actual same-origin links, not undiscovered AJAX endpoints or JS-only interactions. Live-site coverage and Android-device validation remain outstanding. It does not implement downloads, streaming or a browser fallback. No claim of full website parity.

Design inspired by Mihon (source abstraction) and ShowCase (catalogue layout). No source code copied from either. Use only authorized data and respect site terms.

Build: JDK 17, Android SDK 35, Gradle 8.11.1. Run `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Catalogue coverage update
Separate named GET forms are retained; standalone controls are reported rather than guessed. Native cards now retain additional metadata, related catalogue links, and detail facts. Dynamic JavaScript-only endpoints remain unverified. Tests use synthetic fixtures, not live-site parity checks.

## Expanded catalogue navigation
Verified page families include /mostviewed, /actress/ and /tag/, and numeric page links. Native ranking entry, grouped discovered links, directory search, numeric jump, preserved metadata, and pagination loop guard are provided. Ranking time ranges are taken from actual page links. Dynamic option endpoints and exact full site coverage are still unverified; no fabricated query parameters or WebView fallback.

## Native browsing and state improvements
Mixed card/list layouts are parsed together; unrecognized named or empty controls are diagnosed instead of being presented as functional filters. Search on the root catalogue preserves its active query filters and resets pagination; separate GET filter forms retain the search term when their action matches the current path. Native directory pages without movie cards display discovered links. Search history, current list refresh, page-cycle protection and a visible coverage dialog are included. Live AJAX endpoints are still not verified; all tests are synthetic fixtures.

## Reliability update
Fixed invalid title-validation regex found in CI. Added a bounded HTTP cache (honors upstream cache policy, refresh forces network), persistent discovered directory, configurable auto-pagination, native HTML datalist suggestions, additional structured metadata and lazy image attributes, and regression fixtures. These are generic HTML improvements, not verification of undocumented dynamic website requests.

## Native filter and navigation improvements
Filter options preserve HTML optgroups and render lazily, separate form drafts survive switching, disabled fieldsets are excluded, explicit empty choices are submitted, and back navigation retains its original root and visited pages. Appended directory groups stay consistent, and refreshed detail metadata updates saved favorites. No live dynamic endpoints are verified in this change.

## Information architecture (website-led)
Home keeps search, standalone sort, advanced filters, shortcut tags and a single ranking entry. Ranking is a dedicated route with time-period links discovered from the website. Directory only contains tags/categories, people and makers, never sorting or ratings. Detail separates metadata, related categories and related entries. Personal history, settings and diagnostics live under My. Advanced filters are ordered by their semantic role and expanded inline; actual values and requests remain source-defined. Website HTML text was reviewed; pixel-level layout, JavaScript-only filter endpoints and device validation remain unverified.

## Website-like native catalogue layout
The main screen uses the observed website order: catalogue header and ranking link, search, filter/sort row, collapsible tag shortcuts, numbered navigation and a full metadata list. New installs default to a single-column catalogue; existing saved layout preferences are retained. The same cards serve ranking and catalogue routes. Explicit Popular tags containers are recognized where present; fallback discovered links are labelled as shortcuts, not verified popular tags. Real source page links are shown at the top and bottom. This is a native structural adaptation of text-accessible HTML, not a verified pixel-identical reproduction. Featured homepage banner and dynamic JS-only options are not yet implemented. No player, download actions or WebView added.

## Catalogue scrolling alignment
Native catalogue controls now scroll together with the content rather than occupying a permanent fixed header. Explicit popular tags wrap across available width, and numbered navigation exposes available previous/next links. Saveable list state restores the catalogue position when returning to a route; the search keyboard action submits the query. Automatic pagination excludes the full-width header from its threshold. No new site endpoints were verified in this change.

## Magnet metadata display
Native list cards and detail pages now parse explicitly supplied magnet URIs from HTML and common data attributes. Inline table rows retain names, sizes and dates when present; duplicate hashes are merged within each entry. Related cards are kept separate. The original URI can be copied manually. Links are not persisted to the local favorites/history store, and no automatic downloading, torrent client or player is implemented. Selector structure was cross-checked against the public miyabi ProjectJav parser; tests use synthetic links, and live site/device coverage is unverified.

## Magnet name and manual open
Prefer explicit visible filename fields or meaningful row/link labels, with decoded dn as fallback. Reject hash-like names and use an honest missing-name label instead of displaying the hash. Full name text wraps without a fixed line limit; copy and manual Android ACTION_VIEW are separate actions. Missing handlers and permission errors display a toast. No automatic launch or download. Tests use synthetic HTML, and the live page's filename selectors and installed handlers require device verification.

## Strict magnet filename precedence
The decoded URI dn is authoritative when usable. Only explicitly named filename fields are fallback candidates; arbitrary cells, action labels, generic data-name and category/label links are no longer used. Duplicate entries prefer the strongest name source while retaining size/date. Missing names remain missing. Regression fixtures cover category confusion and duplicate name precedence. Live page filename coverage remains unverified.

## Compact source-style metadata rows
The current public homepage text exposes size, S/L statistics, date and an optional row edition marker. Native rows now present those fields first, with filename only when explicitly known, and retain existing manual actions. Missing counts remain null, zero remains zero, and row edition markers are separate from filenames. Synthetic tests cover these cases. Exact live DOM edition selectors and on-device layout remain unverified.

## Catalogue coverage improvements
The homepage now renders an explicitly identified featured directory link and result count when present. Full-size cards expose their existing categorized links. Known query keys shared by compatible GET forms survive changing sort or other filters; separately placed HTML datalists are included. Coverage diagnostics list the seven semantic filter groups, including missing groups. This does not implement or validate JavaScript-only lookup endpoints. Synthetic tests cover the additional HTML structures.

## Navigation and metadata isolation
Pagination now accepts only source links for the same catalogue path and filter query, handles page/p/pageNumber, and enables jumps only when a usable source page link exists. Search text follows the current route. Appended pages preserve result headers. Detail metadata and category links exclude unrelated recommendation cards; synthetic tests cover these regressions. Live JavaScript-only filters remain unverified.

## Filter panel refinement
Compatible GET forms are grouped into one native filter panel only when actions, context and hidden fields match and shared fields agree. Conflicting forms remain independent. Option search matches multiple terms across labels, groups and values; controls show selection counts and per-field reset. Disabled controls no longer remove enabled controls with the same name. Numeric inputs use a numeric keyboard. JavaScript-only dynamic endpoints remain unverified; no new endpoints were invented.

## Directory and detail consistency
Directory entries are restricted to recognized catalogue categories, deduplicated by host/path/query, and updated from existing page metadata. Local directory results are sorted by label and searchable by multiple terms. Explicit detail fields use aligned label/value rows. Dedicated detail content is preferred and unrelated card descriptions are excluded; missing metadata can fall back to the already loaded record for the same URL. Synthetic tests verify these cases. This does not establish complete live site coverage or dynamic endpoints.

## Request lifecycle and paging performance
HTTP requests use cancellation-aware OkHttp callbacks, respect the existing HTTP cache policy, and detect redirect loops while preserving the same-origin checks and body limit. Duplicate in-flight navigation is ignored, explicit refresh still forces network validation, and cross-listing redirects during pagination are rejected. Duplicate-only pages pause automatic pagination; manual continuation stays available. Appending displays loading at the list footer. No new site endpoints or automatic retry loops are introduced. Runtime cancellation and performance still require device validation.

## Shared visual components
CatalogueTheme provides follow-system, light and dark modes saved in settings; system bar icon appearance follows the selected mode. CatalogueSpacing centralizes common padding. CatalogueImage shares aspect ratio, Coil request/crossfade, neutral loading and error states. Metadata actions fit alongside the row on wide layouts and wrap below at smaller widths. Filter sheets respect keyboard and navigation insets. Device-level rendering and performance have not yet been verified.

## Source-driven filter navigation and diagnostics
Observed same-listing links that change only one supported filter family can supplement static forms without invented query values. Ranking labels preserve the original source labels and pagination links are excluded from period navigation. Diagnostics distinguish unpopulated controls, non-GET forms and other unmapped controls. JavaScript-only lookup endpoints remain unverified; this is not full dynamic filter support.

## Structural diagnostics export
The diagnostics screen can save a local TXT containing bounded form/control identifiers, option counts, data-attribute names and coarse same-site route families. No option values, query values, page text, hidden inputs, inline script bodies, cookies or credentials are exported. This helps identify missing controls without assuming undocumented endpoints. Actual JavaScript-backed option retrieval is not implemented or verified by this report. Synthetic regression test checks exclusion of private values.

## Static public script inspection
The diagnostics screen offers an explicit, cancellable static inspection action and a separate TXT export. At most six same-site, query-free .js resources (512 KiB each, 8-second per-file timeout) are read. Literal fetch/XHR/Ajax/axios declarations and parameter names are reported as unverified candidates with coarse route families. Inline script excerpts are scanned locally and not exported. External scripts, redirects, query-bearing resource URLs, and unexpected content types are skipped. No scripts are executed and no candidate endpoint is called. Static heuristics cannot establish dynamically constructed URLs, methods, response formats or full dynamic feature coverage. Tests are synthetic.

## Script inspection v2
The first device report showed six site-script references but only two infrastructure scripts were eligible. The inspector now excludes infrastructure scripts, prioritizes the site's declared /scripts/ resources, accepts .js/.mjs with bounded cache-version parameters, records per-reference eligibility and read sizes, and raises the file cap to 12. Other query-bearing URLs remain excluded. Exported labels omit query values. This is static diagnostic collection only; it does not implement dynamic filtering or execute scripts.

## Structural diagnostics v3
The structure report distinguishes controls with IDs but no names, named controls outside forms, and controls associated with a form through the form attribute. It reports enabled/selected option counts without values. Script reports add bounded file-level counts of event, DOM, transport, response parsing, URL construction, timer and storage syntax markers. These are heuristic diagnostics, not verified event bindings, API definitions or response schemas. No new endpoint access or JavaScript execution is introduced.

## Native form date and draft handling
Named standard date inputs now use an Android date picker and reject invalid calendar dates when building GET form parameters. The filter sheet distinguishes resetting the current form to defaults from restoring its applied state; cancel discards edits. Changes are scoped to the selected compatible form group. ID-only JavaScript controls remain unverified and are not mapped to guessed request keys. Synthetic unit tests cover date validation and draft semantics.
