package com.shery.leo

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class TaskState { QUEUED, RUNNING, DONE, FAILED }

data class BgTask(val id: Long, val text: String, val state: TaskState, val result: String, val time: Long)

/** Background jobs and their results. Saved locked with [SecureStore]; the 30 newest are kept. */
object TaskStore {
    val tasks = mutableStateListOf<BgTask>()
    private lateinit var file: File

    @Synchronized
    fun init(context: Context) {
        file = File(context.filesDir, "tasks.bin")
        if (!file.exists()) return
        try {
            val arr = JSONArray(SecureStore.decryptString(file.readText()))
            tasks.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                // A job that was running when the phone restarted did not finish.
                val state = TaskState.valueOf(o.getString("state")).let { if (it == TaskState.RUNNING || it == TaskState.QUEUED) TaskState.FAILED else it }
                val result = if (state == TaskState.FAILED && o.getString("state") != "FAILED") "It was stopped before it finished." else o.optString("result")
                tasks.add(BgTask(o.getLong("id"), o.getString("text"), state, result, o.getLong("time")))
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun add(text: String): BgTask {
        val t = BgTask(System.currentTimeMillis(), text.trim(), TaskState.QUEUED, "", System.currentTimeMillis())
        tasks.add(0, t)
        while (tasks.size > 30) tasks.removeAt(tasks.size - 1)
        save()
        return t
    }

    @Synchronized
    fun nextQueued(): BgTask? = tasks.lastOrNull { it.state == TaskState.QUEUED }

    @Synchronized
    fun update(id: Long, state: TaskState, result: String = "") {
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) tasks[i] = tasks[i].copy(state = state, result = result)
        save()
    }

    @Synchronized
    fun remove(id: Long) {
        tasks.removeAll { it.id == id }
        save()
    }

    /** Marks every waiting or running job as stopped ("Stop everything"). */
    @Synchronized
    fun cancelAll() {
        for (i in tasks.indices) {
            val t = tasks[i]
            if (t.state == TaskState.QUEUED || t.state == TaskState.RUNNING) {
                tasks[i] = t.copy(state = TaskState.FAILED, result = "Stopped by you.")
            }
        }
        save()
    }

    @Synchronized
    fun clearAll() {
        tasks.clear()
        save()
    }

    @Synchronized
    fun clearFinished() {
        tasks.removeAll { it.state == TaskState.DONE || it.state == TaskState.FAILED }
        save()
    }

    private fun save() {
        if (!::file.isInitialized) return
        try {
            val arr = JSONArray()
            for (t in tasks) {
                arr.put(
                    JSONObject().put("id", t.id).put("text", t.text).put("state", t.state.name)
                        .put("result", t.result).put("time", t.time),
                )
            }
            file.writeText(SecureStore.encryptString(arr.toString()))
        } catch (_: Exception) {
        }
    }
}
