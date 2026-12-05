package com.yagay.yprojectjav

/** Bounded transient page state; fixed app sections are retained separately. */
internal data class PageStateRetention(val retained:List<String>,val evicted:List<String>)

internal fun retainPageState(previous:List<String>,active:String,limit:Int=32):PageStateRetention {
    require(limit>=1)
    val ordered=(previous.filter{it!=active}+active).distinct()
    val fixed=ordered.filter{it.startsWith("tab:")||it.startsWith("profile:")}
    val transient=ordered.filterNot{it in fixed}
    val evicted=transient.dropLast(limit)
    return PageStateRetention(ordered.filterNot{it in evicted},evicted)
}
