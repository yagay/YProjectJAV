package com.yagay.yprojectjav.catalog

import java.text.Normalizer
import java.util.Locale

/** One normalization policy for explicit source metadata, never inferred from file names. */
internal object VariantMetadata {
    const val LABEL="AI DECENSORED"
    private val invisible=Regex("[\\p{Cf}]")
    private val spaces=Regex("[\\s\\p{Z}]+")
    private val separators=Regex("[·•|/;,，；、\\n\\r]+")
    private val aliases=setOf("AI DECENSORED","AI DECENSONRED")
    private fun normalize(text:String)=Normalizer.normalize(text,Normalizer.Form.NFKC)
        .replace(invisible,"").replace(spaces," ").trim().uppercase(Locale.ROOT)
    fun qualified(text:String):Boolean = text.split(separators).any{
        normalize(it).trim(' ','[',']','(',')') in aliases
    }
    fun prefer(first:String,second:String):String=when{
        qualified(first)->LABEL
        qualified(second)->LABEL
        else->first.ifBlank{second}
    }
}
