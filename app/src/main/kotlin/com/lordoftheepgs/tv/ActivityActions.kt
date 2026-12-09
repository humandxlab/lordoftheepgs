package com.lordoftheepgs.tv

import com.lordoftheepgs.core.model.Recording

/** Things the app asks of the activity: system windows, files and other apps. */
interface ActivityActions {
    fun enterPip()
    fun openExternal()
    fun playFile(recording: Recording)
    fun freeBytes(): Long?
    fun backup()
    fun restore()
    fun checkForUpdate()
    fun openCrashLog()
    fun exit()
    fun restart()
    fun storageRoots(): List<java.io.File>
}
