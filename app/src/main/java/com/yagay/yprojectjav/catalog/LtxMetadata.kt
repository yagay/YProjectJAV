package com.yagay.yprojectjav.catalog

import java.net.URLDecoder
import java.text.Normalizer

/** Detect explicit filename/metadata tokens; never search the hash or tracker URL. */
internal object LtxMetadata {
    private val token=Regex("(?<![A-Z0-9])LTX(?:[0-9]+)?(?![A-Z0-9])",RegexOption.IGNORE_CASE)
    private fun matches(text:String)=token.containsMatchIn(Normalizer.normalize(text,Normalizer.Form.NFKC))
    private fun decode(value:String)=runCatching{URLDecoder.decode(value,"UTF-8")}.getOrDefault("")
    fun qualified(item:MagnetItem):Boolean{
        if(matches(item.name)||matches(item.variant))return true
        if(!item.uri.startsWith("magnet:?",ignoreCase=true))return false
        return item.uri.substringAfter('?').substringBefore('#').split('&').any{part->
            part.substringBefore('=').equals("dn",ignoreCase=true)&&matches(decode(part.substringAfter('=',"")))
        }
    }
}
