package live.zerolag.match.calltest.hotspot

/** هل الجهاز على شبكة Match (ملفات التعريف موجودة) */
object MatchPresence {
    @Volatile var onMatch: Boolean = false
}
