package com.yagay.yprojectjav.catalog
import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class ProjectSourceTest {
    @Test fun extractsCardsFiltersAndPage() {
        val html = """<form method="get" action="/"><label for="sort">Sort</label><select id="sort" name="sort"><option value="recent">Recent</option></select><input name="searchTerm"/></form><div class="video-item"><a href="/movie/sample-1">Sample entry</a></div><ul class="pagination"><li class="active">1</li><li><a href="/?page=2">2</a></li></ul>"""
        val p = ProjectSource.parse(Jsoup.parse(html, "https://projectjav.com/"), "https://projectjav.com/")
        assertEquals("Sample entry", p.entries.single().title)
        assertEquals("sort", p.form!!.fields.first().key)
        assertEquals("https://projectjav.com/?page=2", p.next)
    }
    @Test fun preservesCardMetadataAndSeparateForms() {
        val url = "https://projectjav.com/?sort=old&page=3"
        val html = """<form action="/"><select name="sort"><option value="new">New</option><option value="old">Old</option></select></form><form action="/"><input name="searchTerm"/></form><input id="lookup" placeholder="Lookup"/><div class="video-item"><h3><a href="/movie/sample-1">Sample entry</a></h3><a href="/movie/sample-1">2026-01-01 | 123</a><a href="/category/example">Example</a></div>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(2, p.forms.size)
        assertTrue(p.unmapped.contains("Lookup"))
        assertEquals("Sample entry", p.entries.single().title)
        assertTrue(p.entries.single().facts.contains("2026-01-01 | 123"))
        assertEquals("Example", p.entries.single().related.single().label)
        assertEquals(setOf("old"), p.forms.first { it.fields.any { f -> f.key == "sort" } }.fields.single().selected)
    }
    @Test fun groupsRealRouteShapesAndFindsNumericNextPage() {
        val url = "https://projectjav.com/?page=2"
        val html = """<a href="/mostviewed">Ranking</a><a href="/actress/example-1">Performer</a><a href="/tag/example-2">Category</a><a href="/?page=3">3</a><a href="/?page=12">12</a>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(2, p.currentPage)
        assertEquals(12, p.lastPage)
        assertEquals("https://projectjav.com/?page=3", p.next)
        assertEquals(setOf("排行榜", "演员", "标签与分类"), p.groups.map { it.label }.toSet())
    }
    @Test fun searchRetainsExistingRootFiltersButResetsPage() {
        val source = ProjectSource()
        val url = source.searchWithin("https://projectjav.com/?sort=old&page=9&searchTerm=first", "new")
        assertTrue(url.contains("sort=old"))
        assertTrue(url.contains("searchTerm=new"))
        assertFalse(url.contains("page="))
        assertFalse(source.searchWithin("https://projectjav.com/tag/example", "new").contains("/tag/"))
    }

    @Test fun searchDoesNotCarryPrivateParametersFromCurrentAddress() {
        val url = ProjectSource().searchWithin("https://projectjav.com/?sort=old&session_id=secret&access_token=private&email=user%40example.org", "example")
        assertTrue(url.contains("sort=old"))
        assertFalse(url.contains("session_id"))
        assertFalse(url.contains("access_token"))
        assertFalse(url.contains("email="))
    }

    @Test fun applyDoesNotSubmitPrivateFieldsFromActionContextOrHiddenControls() {
        val form = FilterForm(
            action = "https://projectjav.com/?auth_token=private",
            fields = listOf(Filter("sort", "Sort", listOf(Option("Recent", "recent")), false, setOf("recent"))),
            hidden = mapOf("session" to "private", "mode" to "list"),
            contextUrl = "https://projectjav.com/?email=user%40example.org&searchTerm=example",
            preserveKeys = setOf("email")
        )
        val result = ProjectSource().apply(form, emptyMap())
        assertTrue(result.contains("sort=recent"))
        assertTrue(result.contains("mode=list"))
        assertTrue(result.contains("searchTerm=example"))
        assertFalse(result.contains("auth_token"))
        assertFalse(result.contains("session="))
        assertFalse(result.contains("email="))
    }

    @Test fun discoversLinksOutsideKnownCardAndEmptyControls() {
        val url = "https://projectjav.com/"
        val html = """<main><div class="video-item"><h3><a href="/movie/sample-1">First entry</a></h3></div><article><a href="/movie/sample-2">Second entry</a></article><a href="/movie/sample-3">Third entry</a></main><form action="/"><select name="lookup" aria-label="Lookup"></select><input name="searchTerm"/></form>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(3, p.entries.size)
        assertTrue(p.unmapped.contains("Lookup"))
        assertFalse(p.forms.flatMap { it.fields }.any { it.key == "lookup" })
    }

    @Test fun readsNativeDatalistAndMicrodata() {
        val url = "https://projectjav.com/"
        val html = """<form action="/"><input name="lookup" list="choices"/><datalist id="choices"><option value="x" label="Example"/></datalist></form><div class="video-item"><a href="/movie/sample-1">Sample entry</a><meta itemprop="datePublished" content="2026-01-01"/><img data-lazy-src="/sample.jpg"/></div>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals("x", p.forms.single().fields.single().options.single().value)
        assertTrue(p.entries.single().facts.contains("2026-01-01"))
        assertEquals("https://projectjav.com/sample.jpg", p.entries.single().image)
    }
    @Test fun preservesOptionGroupsAndExplicitEmptyValues() {
        val url = "https://projectjav.com/"
        val html = """<form action="/"><select name="sort"><option value="">Default</option><optgroup label="Group"><option value="recent">Recent</option></optgroup><optgroup label="Disabled" disabled><option value="bad">Bad</option></optgroup></select><fieldset disabled><input name="ignored"/></fieldset></form>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        val f = p.forms.single()
        assertEquals(1, f.fields.size)
        assertEquals("Group", f.fields.single().options.last().group)
        assertEquals(2, f.fields.single().options.size)
        assertTrue(ProjectSource().apply(f, mapOf("sort" to setOf(""))).contains("sort="))
    }
    @Test fun separatesSortFromDirectoryAndOrdersForms() {
        val url = "https://projectjav.com/"
        val html = """<form action="/"><input name="searchTerm"/></form><form action="/"><select name="sort"><option value="recent">Recent</option></select><select name="updated"><option value="all">All</option></select><input name="maker"/></form><a href="/tag/example">Category</a><a href="/?sort=recent">Sort</a><a href="/mostviewed">Ranking</a>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(FilterKind.SORT, p.sortControl()!!.second.kind())
        assertEquals(3, p.orderedForms().first().fields.size)
        assertEquals(listOf("Category"), p.navigation.filter { it.isDirectory() }.map { it.label })
        assertEquals(FilterKind.MAKER, p.orderedForms().first().fields.first { it.key == "maker" }.kind())
    }
    @Test fun keepsExplicitPopularSectionAndNumericPageOrder() {
        val url = "https://projectjav.com/"
        val html = """<button aria-controls="popular">Popular tags</button><div id="popular"><a href="/tag/a">A</a><a href="/tag/b">B</a></div><a href="/tag/other">Other</a><div class="pagination"><a href="/?page=12">12</a><a href="/?page=2">2</a></div>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(listOf("A", "B"), page.popularTags.map { it.label })
        assertEquals(listOf("2", "12"), page.numberedPages().map { it.label })
    }
    @Test fun associatesMagnetRowsWithTheCorrectEntry() {
        val base = "https://projectjav.com/"
        val a = "magnet:?xt=urn:btih:" + "1".repeat(40)
        val b = "magnet:?xt=urn:btih:" + "2".repeat(40)
        val html = """<div class="video-item"><h3><a href="/movie/sample-1">Sample one</a></h3><table><tr><td><a href="$a&amp;dn=Example%20file">Magnet</a></td><td>1.2 GB</td><td>01/02/26</td></tr><tr><td><a href="$a">Duplicate</a></td></tr></table></div><div class="video-item"><h3><a href="/movie/sample-2">Sample two</a></h3><button data-magnet="$b">Copy</button></div>"""
        val page = ProjectSource.parse(Jsoup.parse(html, base), base)
        assertEquals(2, page.entries.size)
        val first = page.entries.first().magnets.single()
        assertEquals("Example file", first.name)
        assertEquals("1.2 GB", first.size)
        assertEquals("01/02/26", first.date)
        assertEquals(b, page.entries.last().magnets.single().uri)
    }
    @Test fun detailExcludesRelatedCardMagnets() {
        val url = "https://projectjav.com/movie/sample-1"
        val a = "magnet:?xt=urn:btih:" + "1".repeat(40)
        val b = "magnet:?xt=urn:btih:" + "2".repeat(40)
        val html = """<main><h1>Sample one</h1><table><tr><td><a href="$a">Main link</a></td></tr></table><div class="video-item"><a href="/movie/sample-2">Sample two</a><a href="$b">Related link</a></div></main>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(a, page.detail!!.magnets.single().uri)
        assertEquals(b, page.entries.first { it.url.endsWith("sample-2") }.magnets.single().uri)
    }
    @Test fun readsVisibleMagnetNamesAndRejectsHashLabels() {
        val base = "https://projectjav.com/"
        val hash = "a".repeat(40)
        val link = "magnet:?xt=urn:btih:" + hash
        val html = """<table><tr><td class="torrent-name">Example file name.mkv</td><td><a href="$link">$hash</a></td><td>2 GB</td></tr></table>"""
        val magnets = MagnetParser.parse(Jsoup.parse(html, base))
        assertEquals("Example file name.mkv", magnets.single().name)
        assertEquals("2 GB", magnets.single().size)
        assertEquals("", MagnetParser.parseUri("$link&dn=$hash")!!.name)
        val unnamed = MagnetParser.parse(Jsoup.parse("""<a href="$link">$hash</a>""", base))
        assertEquals("", unnamed.single().name)
    }

    @Test fun usesNameParameterWhenPageHasNoName() {
        val link = "magnet:?xt=urn:btih:" + "b".repeat(40) + "&dn=Example%20file.zip"
        val html = """<table><tr><td>2026-01-02</td><td>5 GB</td><td><a href="${link.replace("&", "&amp;")}">Copy</a></td></tr></table>"""
        assertEquals("Example file.zip", MagnetParser.parse(Jsoup.parse(html)).single().name)
    }

    @Test fun magnetDnWinsOverCategoryAndVisibleLabel() {
        val hash = "c".repeat(40)
        val uri = "magnet:?xt=urn:btih:$hash&dn=Original%20filename.zip"
        val html = """<table><tr><td class="torrent-name">Incorrect visible text</td><td><a href="/tag/example">Long category label</a></td><td><a href="${uri.replace("&", "&amp;")}">Another category</a></td></tr></table>"""
        assertEquals("Original filename.zip", MagnetParser.parse(Jsoup.parse(html)).single().name)
    }

    @Test fun neverUsesGenericCategoryAsMissingName() {
        val uri = "magnet:?xt=urn:btih:" + "d".repeat(40)
        val html = """<table><tr><td><a href="/category/example">Category title</a></td><td data-name="Wrong category">Another category</td><td><a href="$uri" title="Category name">Label</a></td></tr></table>"""
        assertEquals("", MagnetParser.parse(Jsoup.parse(html)).single().name)
    }

    @Test fun duplicateWithDnReplacesWeakerNameAndKeepsMetadata() {
        val uri = "magnet:?xt=urn:btih:" + "e".repeat(40)
        val html = """<table><tr><td class="torrent-name">Fallback file.zip</td><td>2 GB</td><td><a href="$uri">Copy</a></td></tr><tr><td><a href="$uri&amp;dn=Actual%20file.zip">Open</a></td></tr></table>"""
        val item = MagnetParser.parse(Jsoup.parse(html)).single()
        assertEquals("Actual file.zip", item.name)
        assertEquals("2 GB", item.size)
        assertTrue(item.uri.contains("dn=Actual"))
    }

    @Test fun parsesCompactTorrentRowStatisticsSeparatelyFromName() {
        val uri = "magnet:?xt=urn:btih:" + "f".repeat(40)
        val html = """<table><tr><td><a href="$uri">Magnet</a></td><td>3.2gb</td><td>S: 50</td><td>L: 22</td><td>03/12/26</td><td>Example edition</td></tr></table>"""
        val item = MagnetParser.parse(Jsoup.parse(html)).single()
        assertEquals("3.2gb", item.size)
        assertEquals(50, item.seeds)
        assertEquals(22, item.peers)
        assertEquals("03/12/26", item.date)
        assertEquals("Example edition", item.variant)
        assertEquals("", item.name)
    }
    @Test fun preservesMissingAndZeroStatistics() {
        val uri = "magnet:?xt=urn:btih:" + "a".repeat(40)
        val html = """<table><tr><td><a href="$uri">Magnet</a></td><td>S: 0</td></tr></table>"""
        val item = MagnetParser.parse(Jsoup.parse(html)).single()
        assertEquals(0, item.seeds)
        assertNull(item.peers)
        assertEquals("", item.variant)
    }
    @Test fun separateFormsKeepOtherConfirmedQueryFields() {
        val url = "https://projectjav.com/?updated=week&sort=recent&page=4"
        val html = """<form action="/"><select name="sort"><option value="recent">Recent</option><option value="old">Old</option></select></form><form action="/"><select name="updated"><option value="week">Week</option></select></form><form action="/"><input name="lookup" list="external"/></form><datalist id="external"><option value="sample">Sample</option></datalist>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        val sort = p.sortControl()!!
        val result = ProjectSource().apply(sort.first, mapOf("sort" to setOf("old")))
        assertTrue(result.contains("updated=week"))
        assertTrue(result.contains("sort=old"))
        assertFalse(result.contains("page="))
        assertEquals("sample", p.forms.flatMap { it.fields }.first { it.key == "lookup" }.options.single().value)
    }

    @Test fun extractsExplicitResultCountAndFeaturedNavigation() {
        val url = "https://projectjav.com/"
        val html = """<section><a href="/actress/example">Example Movies &gt;&gt;&gt;</a></section><span>10,000+ movies</span><div class="video-item"><a href="/movie/example-1">Example entry</a></div>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals("10,000+ movies", page.resultCount)
        assertEquals("Example", page.featured?.label)
    }

    @Test fun excludesUnrelatedPaginationAndRetainsQuery() {
        val url = "https://projectjav.com/?sort=recent&p=2"
        val html = """<nav class="pagination"><a href="/?sort=recent&amp;p=3">3</a><a href="/?sort=recent&amp;p=10">10</a><a href="/?sort=old&amp;p=99">99</a><a rel="next" href="/tag/example?p=3">Next</a></nav>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(2, p.currentPage)
        assertEquals(10, p.lastPage)
        assertEquals(listOf("3", "10"), p.numberedPages().map { it.label })
        assertEquals("https://projectjav.com/?sort=recent&p=3", p.next)
        assertEquals("https://projectjav.com/?sort=recent&p=6", p.jumpAddress(6))
        assertNull(p.jumpAddress(99))
    }
    @Test fun detailMetadataExcludesRecommendedEntries() {
        val url = "https://projectjav.com/movie/sample-1"
        val html = """<main><h1>Example</h1><dl><dt>Publisher</dt><dd>Main publisher</dd></dl><div class="video-item"><a href="/movie/sample-2">Related entry</a><dl><dt>Publisher</dt><dd>Other publisher</dd></dl><a href="/tag/other">Other category</a></div></main>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertTrue(page.detail!!.facts.contains("Publisher: Main publisher"))
        assertFalse(page.detail!!.facts.contains("Publisher: Other publisher"))
        assertTrue(page.detail!!.related.isEmpty())
    }
    @Test fun mergesOnlyCompatibleFilterPanels() {
        val url = "https://projectjav.com/"
        val html = """<form action="/"><input name="searchTerm"/></form><form action="/"><select name="sort"><option value="recent">Recent</option></select></form><form action="/"><input type="hidden" name="mode" value="separate"/><input name="lookup"/></form>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(2, page.filterPanels().size)
        assertTrue(page.filterPanels().any { it.fields.map(Filter::key).toSet() == setOf("searchTerm", "sort") })
    }

    @Test fun disabledDuplicateDoesNotRemoveEnabledField() {
        val url = "https://projectjav.com/"
        val html = """<form><fieldset disabled><input name="lookup" value="wrong"/></fieldset><input name="lookup" value="correct"/><select name="sort"><option disabled selected value="wrong">Wrong</option><option value="recent">Recent</option></select></form>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(setOf("correct"), page.forms.single().fields.first { it.key == "lookup" }.selected)
        assertEquals(setOf("recent"), page.forms.single().fields.first { it.key == "sort" }.selected)
    }

    @Test fun optionSearchMatchesMultipleTerms() {
        val field = Filter("sample", "Sample", listOf(Option("Example item", "a", "Group one"), Option("Example item", "b", "Group two")), true)
        assertEquals(listOf("b"), field.matchingOptions("example two").map(Option::value))
    }

    @Test fun normalizesDirectoryWithoutMixingNavigationTypes() {
        val links = listOf(NavLink("Example", "https://projectjav.com/tag/example?a=1&b=2"), NavLink("Duplicate", "https://www.projectjav.com/tag/example?b=2&a=1"), NavLink("Sort", "https://projectjav.com/?sort=recent"))
        assertEquals(listOf("Example"), directoryLinks(links).map { it.label })
    }
    @Test fun preservesExplicitFieldsAndFallbackMetadata() {
        val url = "https://projectjav.com/movie/sample-1"
        val a = Entry(url, "Example", facts = listOf("Publisher: Example", "Duration：90 minutes", "2026-01-01"))
        assertEquals(listOf(DetailField("Publisher", "Example"), DetailField("Duration", "90 minutes")), a.detailFields())
        val b = Entry(url, "New title").withFallbackMetadata(a)
        assertEquals(a.facts, b.facts)
        assertEquals("New title", b.title)
    }
    @Test fun detailUsesOwnDescriptionNotRecommendedDescription() {
        val url = "https://projectjav.com/movie/sample-1"
        val html = """<main><div class="movie-detail"><h1>Example</h1><p class="synopsis">Own summary</p></div><article><a href="/movie/sample-2">Related</a><p class="synopsis">Other summary</p></article></main>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals("Own summary", page.description)
    }
    @Test fun identifiesDuplicateOnlyPagination() {
        val base = "https://projectjav.com/"
        val first = ProjectSource.parse(Jsoup.parse("""<div class="video-item"><a href="/movie/example-1">Example one</a></div>""", base), base)
        val next = first.copy(url = base + "?page=2")
        assertFalse(hasNewCatalogueItems(first, next))
        assertTrue(hasNewCatalogueItems(first, next.copy(entries = next.entries + Entry(base + "movie/example-2", "Example two"))))
    }
    @Test fun recognizesOnlyObservedFilterLinksPreservingContext() {
        val url = "https://projectjav.com/?searchTerm=example"
        val links = listOf(NavLink("Recent", url + "&sort=recent"), NavLink("Week", url + "&updated=week"), NavLink("Different", "https://projectjav.com/?sort=recent"), NavLink("Page", url + "&page=2"))
        val filters = observedLinkFilters(url, links)
        assertEquals(setOf(FilterKind.SORT, FilterKind.UPDATED), filters.map { it.kind }.toSet())
        assertEquals(listOf("Recent"), filters.first { it.kind == FilterKind.SORT }.links.map { it.label })
    }

    @Test fun describesUnmappedDynamicControlsWithoutGuessingEndpoints() {
        val url = "https://projectjav.com/"
        val html = """<form><select name="actor" aria-label="Actor"></select><input name="searchTerm"/></form><a href="/?sort=recent">Recent</a>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(FilterKind.SORT, page.linkFilters.single().kind)
        assertTrue(page.controlDiagnostics.any { it.label == "Actor" && it.reason.contains("动态来源未验证") })
    }

    @Test fun structureReportDoesNotExportPrivateValuesOrScriptBodies() {
        val url = "https://projectjav.com/?searchTerm=private-query"
        val html = """<form action="/"><select name="sample" data-ajax-url="/api/lookup?token=private-token"><option value="private-option">private-label</option></select><input type="hidden" name="session" value="private-session"/></form><script>private-script</script><p>private-content</p>"""
        val report = SourceInspection.inspect(Jsoup.parse(html, url), url)
        assertTrue(report.contains("name=sample"))
        assertTrue(report.contains("data-ajax-url"))
        assertTrue(report.contains("options=1"))
        assertFalse(report.contains("private-"))
    }

    @Test fun excludesContactFormFromCatalogueFilters() {
        val url = "https://projectjav.com/"
        val html = """<form method="get" action="/"><input type="search" name="searchTerm"></form>
            <form method="get" action="/"><textarea name="message" required></textarea>
            <input type="email" name="email"><input name="website"></form>"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(listOf("searchTerm"), page.forms.flatMap { it.fields }.map { it.key })
        assertFalse(page.forms.any { "message" in it.preserveKeys || "website" in it.preserveKeys })
    }

    @Test fun namedDateFieldRejectsInvalidCalendarDates() {
        val form = FilterForm("https://projectjav.com/", listOf(Filter("date", "Date", emptyList(), false, text = true, inputType = "date")), emptyMap())
        val source = ProjectSource()
        assertTrue(source.apply(form, mapOf("date" to setOf("2024-02-29"))).contains("date=2024-02-29"))
        assertFalse(source.apply(form, mapOf("date" to setOf("2025-02-29"))).contains("date="))
        assertFalse(source.apply(form, mapOf("date" to setOf("2026-13-01"))).contains("date="))
        assertFalse(source.apply(form, mapOf("date" to setOf("2026-1-1"))).contains("date="))
    }

    @Test fun formDraftDefaultsAndAppliedValuesAreDistinct() {
        val form = FilterForm("https://projectjav.com/", listOf(
            Filter("sort", "Sort", listOf(Option("Default", ""), Option("Old", "old")), false, setOf("old"), defaults = setOf("")),
            Filter("date", "Date", emptyList(), false, setOf("2024-02-29"), text = true, defaults = emptySet(), inputType = "date")
        ), emptyMap())
        val initial = form.appliedValues()
        val reset = form.defaultValues()
        assertEquals(mapOf("sort" to setOf("old"), "date" to setOf("2024-02-29")), initial)
        assertEquals(mapOf("sort" to setOf(""), "date" to emptySet<String>()), reset)
        assertEquals(2, form.changedFields(reset))
        assertEquals(0, form.changedFields(initial))
    }

    @Test fun explicitFormOwnershipDoesNotLeakControlsAcrossForms() {
        val url = "https://projectjav.com/"
        val html = """<form id="first" action="/"><input name="searchTerm">
            <input name="lookup" form="second"><input name="orphan" form="missing">
            <input name="unowned" form=""></form>
            <form id="second" action="/browse"><select name="sort"><option value="recent">Recent</option></select></form>
            <fieldset disabled><input name="disabledExternal" form="second"></fieldset>
            <input name="external" form="second">"""
        val page = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(setOf("searchTerm"), page.forms.single { it.action == url }.fields.map { it.key }.toSet())
        assertEquals(setOf("lookup", "sort", "external"), page.forms.single { it.action.endsWith("/browse") }.fields.map { it.key }.toSet())
    }

    @Test fun rejectsForeignAndInsecureUrls() {
        assertFalse(ProjectSource.isAllowed("https://projectjav.com.example.org/"))
        assertFalse(ProjectSource.isAllowed("http://projectjav.com/"))
        assertFalse(ProjectSource.isAllowed("https://other.example/"))
        assertTrue(ProjectSource.isAllowed("https://projectjav.com/"))
    }
    @Test fun preservesMultipleValues() {
        val form = FilterForm("https://projectjav.com/", listOf(Filter("category", "Category", listOf(Option("One", "1"), Option("Two", "2")), true)), emptyMap())
        val url = ProjectSource().apply(form, mapOf("category" to setOf("1", "2")))
        assertTrue(url.contains("category=1"))
        assertTrue(url.contains("category=2"))
    }
}
