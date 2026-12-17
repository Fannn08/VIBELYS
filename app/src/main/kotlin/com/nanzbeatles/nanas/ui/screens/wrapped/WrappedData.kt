/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.ui.screens.wrapped

data class MessagePair(val range: LongRange, val tease: String, val reveal: String)

object WrappedRepository {
    private val messagesId = listOf(
        MessagePair(0L..999L, "Semoga Anda tidak kecewa...", "Hanya **%d menit**. Baru pemanasan ya?"),
        MessagePair(0L..999L, "Baru coba-coba, ya?", "**%d menit** hanyalah celupan singkat di samudra musik."),
        MessagePair(0L..999L, "Jadwal padat bulan ini?", "**%d menit** singkat, manis, dan pas."),
        MessagePair(0L..999L, "Kata orang diam itu emas...", "Tapi Anda memilih **%d menit** nada musik."),

        MessagePair(1000L..4999L, "Sepertinya Anda baru menemukan VIBELYS...", "Dan Anda mendedikasikan **%d menit** untuk alunan lagu."),
        MessagePair(1000L..4999L, "Anda punya kesibukan lain di luar musik.", "**%d menit** adalah keseimbangan yang sehat. Luar biasa."),
        MessagePair(1000L..4999L, "Tidak terlalu sepi, tidak terlalu ramai.", "Suasana yang pas selama **%d menit**."),
        MessagePair(1000L..4999L, "Persinggahan santai dalam hari-hari Anda.", "Terima kasih telah mampir selama **%d menit**."),

        MessagePair(5000L..14999L, "Musik benar-benar bagian dari hidup Anda.", "**%d menit** adalah lagu tema yang solid untuk perjalanan Anda."),
        MessagePair(5000L..14999L, "Kami sering melihat Anda di sini.", "Selalu menciptakan suasana terbaik selama **%d menit**."),
        MessagePair(5000L..14999L, "Perjalanan Anda pasti menyenangkan.", "**%d menit** penuh dengan melodi indah."),
        MessagePair(5000L..14999L, "Konsisten. Andal. Berirama.", "Anda tahu apa yang Anda suka, selama **%d menit**."),

        MessagePair(15000L..39999L, "Apakah Anda pernah melepas headphone?", "**%d menit** membuktikan musik adalah oksigen Anda."),
        MessagePair(15000L..39999L, "Baterai ponsel Anda memohon istirahat.", "Tapi telinga Anda sangat menikmati **%d menit** ini."),
        MessagePair(15000L..39999L, "Energi Pemeran Utama terpancar!", "Hidup Anda terasa seperti film selama **%d menit**."),
        MessagePair(15000L..39999L, "Berjalan, bekerja, hingga tidur...", "Selalu ada lagu yang berputar selama **%d menit** ini."),

        MessagePair(40000L..Long.MAX_VALUE, "Apakah Anda... baik-baik saja?", "Anda benar-benar hidup di aplikasi ini selama **%d menit**."),
        MessagePair(40000L..Long.MAX_VALUE, "Kami agak khawatir dengan telinga Anda.", "Perilaku 1% teratas. **%d menit** ini benar-benar legendaris."),
        MessagePair(40000L..Long.MAX_VALUE, "Keheningan terasa menakutkan, kan?", "Dinding alunan suara tiada henti selama **%d menit**."),
        MessagePair(40000L..Long.MAX_VALUE, "Penguji Ketahanan Sejati.", "Anda membuat pemutar musik bekerja lembur selama **%d menit**.")
    )

    private val messagesEn = listOf(
        MessagePair(0L..999L, "Hope you're not disappointed...", "Just **%d minutes**. Just warming up, right?"),
        MessagePair(0L..999L, "Just testing the waters?", "**%d minutes** is a quick dip in the ocean of music."),
        MessagePair(0L..999L, "Busy schedule this month?", "**%d minutes** — short, sweet, and right on point."),
        MessagePair(0L..999L, "They say silence is golden...", "But you chose **%d minutes** of musical notes."),

        MessagePair(1000L..4999L, "Looks like you just discovered VIBELYS...", "And dedicated **%d minutes** to great tunes."),
        MessagePair(1000L..4999L, "You have a life outside of music.", "**%d minutes** is a healthy balance. Awesome."),
        MessagePair(1000L..4999L, "Not too quiet, not too loud.", "The right vibe for **%d minutes**."),
        MessagePair(1000L..4999L, "A chill stop in your daily routine.", "Thanks for dropping by for **%d minutes**."),

        MessagePair(5000L..14999L, "Music is truly part of your life.", "**%d minutes** is a solid soundtrack for your journey."),
        MessagePair(5000L..14999L, "We see you here a lot.", "Always setting the best mood for **%d minutes**."),
        MessagePair(5000L..14999L, "Your journey must be fun.", "**%d minutes** filled with beautiful melodies."),
        MessagePair(5000L..14999L, "Consistent. Reliable. Rhythmic.", "You know what you like, for **%d minutes**."),

        MessagePair(15000L..39999L, "Do you ever take your headphones off?", "**%d minutes** proves music is your oxygen."),
        MessagePair(15000L..39999L, "Your phone battery is begging for a break.", "But your ears loved every bit of these **%d minutes**."),
        MessagePair(15000L..39999L, "Main Character Energy!", "Your life felt like a movie for **%d minutes**."),
        MessagePair(15000L..39999L, "Walking, working, sleeping...", "There was always a song playing for **%d minutes**."),

        MessagePair(40000L..Long.MAX_VALUE, "Are you... okay?", "You practically lived in this app for **%d minutes**."),
        MessagePair(40000L..Long.MAX_VALUE, "We're slightly worried about your ears.", "Top 1% behavior. These **%d minutes** are legendary."),
        MessagePair(40000L..Long.MAX_VALUE, "Silence is scary, isn't it?", "A non-stop wall of sound for **%d minutes**."),
        MessagePair(40000L..Long.MAX_VALUE, "True Endurance Tester.", "You had the music player working overtime for **%d minutes**.")
    )

    fun getMessage(minutes: Long): MessagePair {
        val isId = com.nanzbeatles.nanas.utils.AppLocaleManager.isIndonesianActive()
        val list = if (isId) messagesId else messagesEn
        val possibleMessages = list.filter { minutes in it.range }
        val chosenMessage = if (possibleMessages.isNotEmpty()) {
            possibleMessages.random()
        } else {
            if (isId) {
                MessagePair(0L..Long.MAX_VALUE, "Sepertinya hitungan terlewat!", "Tapi Anda jelas mendengarkan **%d menit** musik.")
            } else {
                MessagePair(0L..Long.MAX_VALUE, "Looks like we lost count!", "But you definitely listened to **%d minutes** of music.")
            }
        }
        return chosenMessage.copy(
            reveal = chosenMessage.reveal.format(minutes)
        )
    }
}
