package com.peng.powerbubble

import java.io.IOException

/** 极简 root 命令执行封装：只用于 reboot / 唤醒键事件。 */
object RootShell {

    @Volatile
    var cachedHasRoot: Boolean = false

    data class Result(val ok: Boolean, val output: String)

    /** 探测一次 root，结果缓存到 cachedHasRoot。 */
    fun probeRoot(): Boolean {
        val r = run("id", timeoutMs = 4000)
        val has = r.ok && r.output.contains("uid=0")
        cachedHasRoot = has
        return has
    }

    fun run(cmd: String, timeoutMs: Long = 8000): Result {
        return try {
            val process = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            try {
                val out = StringBuilder()
                val reader = process.inputStream.bufferedReader()
                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = CharArray(256)
                while (true) {
                    if (reader.ready()) {
                        val n = reader.read(buf)
                        if (n <= 0) break
                        out.append(buf, 0, n)
                        continue
                    }
                    if (!process.isAlive) {
                        // 收尾：把残留输出读干净
                        while (reader.ready()) {
                            val n = reader.read(buf)
                            if (n <= 0) break
                            out.append(buf, 0, n)
                        }
                        break
                    }
                    if (System.currentTimeMillis() > deadline) break
                    Thread.sleep(20)
                }

                val code = try {
                    if (process.waitFor() > 0) 1 else 0
                } catch (e: Exception) {
                    -1
                }
                Result(code == 0, out.toString().trim())
            } finally {
                runCatching { process.destroy() }
            }
        } catch (e: IOException) {
            Result(false, "su 不可用：${e.message}")
        } catch (e: Exception) {
            Result(false, e.message ?: "未知错误")
        }
    }
}
