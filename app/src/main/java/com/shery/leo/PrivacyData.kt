package com.shery.leo

import android.content.Context
import java.io.File

/** What RIYA keeps on the phone, with a way to delete each part. */
object PrivacyData {
    class Item(val title: String, val where: String, val amount: () -> String, val delete: () -> Unit)

    private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

    private fun folderCount(dir: File?): Int = dir?.listFiles()?.count { it.isFile } ?: 0

    fun items(context: Context, prefs: Prefs): List<Item> = listOf(
        Item("Chats", "Locked on this phone", { count(ChatStore.chats.size, "chat", "chats") }) { ChatStore.clearAll() },
        Item("Memory", "Locked on this phone", { count(MemoryStore.all().size, "item", "items") }) { MemoryStore.deleteAll() },
        Item("Secretary log", "Locked on this phone", { count(SecretaryStore.log.size, "entry", "entries") }) { SecretaryStore.clear() },
        Item("Intruder pictures", "Locked on this phone", { count(IntruderStore.entries.size, "entry", "entries") }) { IntruderStore.clear() },
        Item("Face data", "Locked on this phone", { if (FaceStore.isEnrolled()) "Registered" else "None" }) { FaceStore.clear() },
        Item("Background jobs and results", "Locked on this phone", { count(TaskStore.tasks.size, "job", "jobs") }) { TaskStore.clearAll() },
        Item("Usage counts", "This phone", { count(UsageStore.lastDays(30).count { it.second.callSec + it.second.chat + it.second.images > 0 }, "day", "days") }) { UsageStore.clear() },
        Item("Activity log", "In memory only", { count(ActivityLog.lines.size, "line", "lines") }) { ActivityLog.clear() },
        Item(
            "Wallpapers and characters you added",
            "This phone",
            { count(folderCount(WallState.dir) + folderCount(CharacterStore.dir(context)), "file", "files") },
        ) {
            WallState.dir?.listFiles()?.forEach { it.delete() }
            CharacterStore.dir(context).listFiles()?.forEach { it.delete() }
            prefs.charactersJson = "[]"
            prefs.characterId = "neon"
            prefs.wallpaperId = "none"
            WallState.id = "none"
        },
    )

    /** Deletes all of the above and forgets every setting and key, so the app starts as new. */
    fun deleteEverything(context: Context, prefs: Prefs) {
        EmergencyStop.run(context)
        items(context, prefs).forEach { it.delete() }
        prefs.clearAll()
        WallState.id = "none"
    }
}
