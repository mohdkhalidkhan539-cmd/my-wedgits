package com.stickerbook.app.voice

/**
 * Hindi in English letters, the way it is typed in a chat ("kal subah bank jana hai"): the listener writes it in Hindi letters, the owner
 * reads it in these, and the typewriter has no others. English words are left as they are.
 */
object Latin {
    private val CONS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n", 'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n", 'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'ळ' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
    )
    private val DOTTED = mapOf('क' to "q", 'ख' to "kh", 'ग' to "g", 'ज' to "z", 'फ' to "f", 'ड' to "d", 'ढ' to "dh")
    private val WHOLE = mapOf('\u0958' to "क़", '\u0959' to "ख़", '\u095A' to "ग़", '\u095B' to "ज़", '\u095C' to "ड़", '\u095D' to "ढ़", '\u095E' to "फ़")
    // long vowels are told apart later, when it's clear where in the word they stand
    private val SIGN = mapOf('ा' to "A", 'ि' to "i", 'ी' to "I", 'ु' to "u", 'ू' to "U", 'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॅ' to "e", 'ॉ' to "o", 'ॆ' to "e", 'ॊ' to "o")
    private val ALONE = mapOf('अ' to "a", 'आ' to "A", 'इ' to "i", 'ई' to "I", 'उ' to "u", 'ऊ' to "U", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऍ' to "e", 'ॲ' to "e")

    private fun words(s: String) = s.trim().split(Regex("\\s+")).associate { it.substringBefore('=') to it.substringAfter('=').replace('_', ' ') }
    /** what the rules would spell oddly, and English words the listener may write in Hindi letters */
    private val KNOWN = words("""
        है=hai हैं=hain में=mein मैं=main नहीं=nahi हूँ=hoon हूं=hoon यह=yeh वह=woh ये=ye वो=wo और=aur कहना=kehna कहा=kaha रहना=rehna पहले=pehle पहला=pehla पहली=pehli लिए=liye लिये=liye चाहिए=chahiye गई=gayi गए=gaye आई=aayi हुई=hui हुए=hue
        दिए=diye किए=kiye लेकिन=lekin क्योंकि=kyunki क्यों=kyun कुछ=kuch अच्छा=accha अच्छी=acchi अच्छे=acche मुझे=mujhe तुझे=tujhe जनवरी=January फरवरी=February फ़रवरी=February मार्च=March अप्रैल=April मई=May जून=June जुलाई=July अगस्त=August सितंबर=September
        अक्टूबर=October नवंबर=November दिसंबर=December मंडे=Monday ट्यूजडे=Tuesday वेडनेसडे=Wednesday थर्सडे=Thursday फ्राइडे=Friday सैटरडे=Saturday संडे=Sunday बैंक=bank कार्ड=card डॉक्टर=doctor डाक्टर=doctor ऑफिस=office ऑफ़िस=office फोन=phone फ़ोन=phone मीटिंग=meeting टिकट=ticket
        कैब=cab टैक्सी=taxi ट्रेन=train स्टेशन=station स्कूल=school कॉलेज=college हॉस्पिटल=hospital मोबाइल=mobile लैपटॉप=laptop चार्जर=charger गिफ्ट=gift गिफ़्ट=gift पार्टी=party बर्थडे=birthday वेडिंग=wedding शॉपिंग=shopping मार्केट=market मॉल=mall बिल=bill पेमेंट=payment ऑर्डर=order
        ऑनलाइन=online मैसेज=message मेसेज=message कॉल=call ईमेल=email वीडियो=video फिल्म=film फ़िल्म=film टाइम=time प्लान=plan होटल=hotel रूम=room बुक=book बुकिंग=booking फ्लाइट=flight एयरपोर्ट=airport रिपोर्ट=report टेस्ट=test क्लास=class टीचर=teacher एग्जाम=exam फॉर्म=form पासपोर्ट=passport
        लाइट=light गैस=gas कार=car बाइक=bike पेट्रोल=petrol सर्विस=service डिलीवरी=delivery पार्सल=parcel लिस्ट=list वर्क=work प्रोजेक्ट=project ओके=okay सॉरी=sorry प्लीज=please प्लीज़=please एंड=and बाय=buy फॉर=for बिफोर=before
    """)

    fun of(text: String): String {
        if (text.none { it in '\u0900'..'\u097F' }) return text
        val out = StringBuilder(); val w = StringBuilder()
        fun flush() { if (w.isNotEmpty()) { out.append(word(w.toString())); w.clear() } }
        for (c in text) when (c) {
            '।', '॥' -> { flush(); while (out.endsWith(" ")) out.setLength(out.length - 1); out.append('.') }
            in '०'..'९' -> { flush(); out.append('0' + (c - '०')) }
            '\u200C', '\u200D' -> {}
            in '\u0900'..'\u097F' -> w.append(WHOLE[c] ?: c)
            else -> { flush(); out.append(c) }
        }
        flush()
        // a sentence begins with a capital
        var up = true
        for (i in out.indices) { if (out[i].isLetterOrDigit()) { if (up) out[i] = out[i].uppercaseChar(); up = false } else if (out[i] == '.' || out[i] == '?' || out[i] == '!') up = i + 1 >= out.length || out[i + 1] == ' ' }
        return out.toString()
    }

    /** One beat: what is said before the vowel, the vowel (empty: none), and a sound through the nose after it. */
    private class Beat(val cons: String, var vowel: String, /** not written, only meant */ var meant: Boolean, val joined: Boolean, var nose: Boolean = false)

    private fun word(s: String): String {
        KNOWN[s]?.let { return it }
        val b = ArrayList<Beat>(); var held = ""; var joined = false; var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c in CONS -> {
                    var t = CONS.getValue(c); if (s.getOrNull(i + 1) == '़') { t = DOTTED[c] ?: t; i++ }
                    if (c == 'ज' && s.startsWith("ज्ञ", i)) { t = "gy"; i += 2 }
                    if (s.getOrNull(i + 1) == '्') { held += t; joined = true; i++ } else { b += Beat(held + t, "a", true, joined); held = ""; joined = false }
                }
                c in SIGN -> b.lastOrNull()?.let { it.vowel = SIGN.getValue(c); it.meant = false }
                c in ALONE -> b += Beat("", ALONE.getValue(c), false, false)
                c == 'ं' || c == 'ँ' || c == 'ः' -> b.lastOrNull()?.nose = c != 'ः'
            }
            i++
        }
        if (held.isNotEmpty()) b += Beat(held, "", false, true)
        if (b.isEmpty()) return ""
        // the meant "a" isn't spoken at the end, nor between two beats that have their own
        val last = b.last()
        if (b.size > 1 && last.meant && !last.nose && !(last.joined && last.cons.last() in "ryv")) last.vowel = ""
        for (k in b.size - 2 downTo 1) if (b[k].meant && !b[k].nose && !b[k].joined && !b[k + 1].joined && b[k + 1].vowel.isNotEmpty() && b[k + 1].cons.isNotEmpty() && b[k - 1].vowel.isNotEmpty()) b[k].vowel = ""
        val beats = b.count { it.vowel.isNotEmpty() }
        val out = StringBuilder()
        for ((k, x) in b.withIndex()) {
            val end = k == b.size - 1; val before = b.getOrNull(k - 1)?.vowel
            var v = when (x.vowel) {
                "A" -> if (k == 0 && x.cons.isEmpty() && b.size > 1 || !end && beats == 1) "aa" else "a"
                "I" -> if (!end && beats == 1) "ee" else "i"
                "U" -> if (!end && beats == 1) "oo" else "u"
                else -> x.vowel
            }
            if (x.cons.isEmpty() && v == "e" && before != null && before in setOf("i", "I", "A", "o")) v = "ye"
            out.append(if (x.cons == "v" && v.startsWith("a") && v != "ai") "w" else x.cons).append(v)
            if (x.nose) out.append(if (b.getOrNull(k + 1)?.cons?.firstOrNull() in setOf('p', 'b', 'm')) "m" else "n")
        }
        return out.toString()
    }
}
