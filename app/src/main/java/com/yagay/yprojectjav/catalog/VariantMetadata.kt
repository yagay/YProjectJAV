package com.yagay.yprojectjav.catalog

import java.text.Normalizer
import java.util.Locale

/** One normalization policy for explicit source metadata, never inferred from file names. */
internal object VariantMetadata {
    const val LABEL="AI DECENSORED"
    private val invisible=Regex("[\\p{Cf}]")
    private val spaces=Regex("[\\s\\p{Z}]+")
    private val separators=Regex("[·•|/;,，；、\\n\\r]+")
    private val aliases=setOf("DECENSORED","DECENSONRED","DECENSORRED","DECENSOERD","DECENSOREDDED","DECENSORSED","DECENSORED")
    private val edgeDecoration=Regex("^[\\p{Ps}\\p{Pe}\\p{Pi}\\p{Pf}\\p{So}\\p{Sk}\\p{M}*]+|[\\p{Ps}\\p{Pe}\\p{Pi}\\p{Pf}\\p{So}\\p{Sk}\\p{M}*]+$")
    private val prefix=Regex("^AI[\\s\\p{Pd}_]+([A-Z]+)$")
    private fun normalize(text:String)=Normalizer.normalize(text,Normalizer.Form.NFKC)
        .replace(invisible,"").replace(spaces," ").trim().uppercase(Locale.ROOT)
    private fun undecorate(text:String):String{
        var current=text
        repeat(4){current=current.replace(edgeDecoration,"").trim()}
        return current
    }
    fun qualified(text:String):Boolean = text.split(separators).any{
        val word=prefix.matchEntire(undecorate(normalize(it)))?.groupValues?.get(1)
        word!=null&&word in aliases
    }
    /** Export only short, version-like metadata; escape spaces and non-ASCII for the log token format. */
    fun diagnosticText(text:String):String{
        if(text.isBlank())return "absent"
        if(text.length>32||text.any{it.isISOControl()&&it!='\t'})return "withheld"
        val upper=normalize(text)
        if(!upper.contains("AI")||!upper.contains("DECENS"))return "withheld"
        // Reject URLs, filenames, hashes, numbers, and unrelated words. Only short label-like text is eligible.
        if(upper.any{it.isDigit()||it in "/\\:@."})return "withheld"
        val words=Regex("[A-Z]+").findAll(upper).map{it.value}.toList()
        if(words.size !in 2..3||words.first()!="AI"||words.drop(1).any{!it.startsWith("DECENS")&&it!="ORED"})return "withheld"
        val encoded=buildString{
            text.forEach{ch->
                if(ch in 'A'..'Z'||ch in 'a'..'z'||ch=='-'||ch=='_')append(ch)
                else append("_u").append(ch.code.toString(16).padStart(4,'0'))
            }
        }
        return encoded.takeIf{it.length<=96}?:"withheld"
    }
    fun prefer(first:String,second:String):String=when{
        qualified(first)->LABEL
        qualified(second)->LABEL
        else->first.ifBlank{second}
    }
}
