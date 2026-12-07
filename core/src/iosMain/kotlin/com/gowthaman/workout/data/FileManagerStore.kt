package com.gowthaman.workout.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.closeFile
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.fileHandleForWritingAtPath
import platform.Foundation.seekToEndOfFile
import platform.Foundation.stringByAppendingPathComponent
import platform.Foundation.writeData
import platform.Foundation.writeToFile

/**
 * [DocumentStore] over a directory on disk, reached through `NSFileManager`.
 *
 * The same shape as the CLI's `DirectoryStore` and for the same reason: once the platform
 * has decided which directory, holding a few dozen text files is not a problem that needs
 * solving twice. Everything above this -- which files exist, what a row looks like, when a
 * month is rewritten -- is in :core already.
 *
 * On iOS that directory is the app's own `Documents`, not a folder somebody picked. That
 * is the ruling in `docs/ios-port.md`: reaching outside the sandbox means
 * `UIDocumentPickerViewController`, security-scoped URLs and bookmarks re-resolved on
 * every launch, in exchange for a sync story iOS does not really have anyway. Documents is
 * visible in the Files app -- given `UIFileSharingEnabled` and
 * `LSSupportsOpeningDocumentsInPlace` in `Info.plist` -- so the CSVs can still be read,
 * copied and backed up by their owner, which is the part that matters.
 *
 * Forgiving rather than strict, as the port asks: a missing or unreadable file reads as
 * null. A directory other programs also write into is a normal state here, not an error.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class FileManagerStore(private val dir: String) : DocumentStore {

    private val files = NSFileManager.defaultManager

    override fun list(): List<String> =
        (files.contentsOfDirectoryAtPath(dir, error = null) ?: emptyList<Any?>())
            .filterIsInstance<String>()
            .filter { isFile(pathOf(it)) }

    override fun read(name: String): String? {
        val data = files.contentsAtPath(pathOf(name)) ?: return null
        return NSString.create(data = data, encoding = NSUTF8StringEncoding) as String?
    }

    /**
     * Atomically, which is how this one truncates.
     *
     * `writeToFile:atomically:` writes a temporary file and renames it over the old one, so
     * a shorter document never leaves the tail of a longer one behind -- the corruption the
     * port warns about, and the kind CSV parsing does not catch. The rename also means a
     * sync client watching the folder never sees a half-written month.
     */
    override fun write(name: String, text: String) {
        text.toData()?.writeToFile(pathOf(name), atomically = true)
    }

    /**
     * Appends by hand, because Foundation has no append.
     *
     * A file handle opened for writing starts at the beginning and overwrites, so the seek
     * is not a detail. When the file does not exist yet there is no handle to open, and
     * creating it with the data is the whole append.
     */
    override fun append(name: String, text: String) {
        val data = text.toData() ?: return
        val path = pathOf(name)
        val handle = NSFileHandle.fileHandleForWritingAtPath(path)
        if (handle == null) {
            files.createFileAtPath(path, contents = data, attributes = null)
            return
        }
        handle.seekToEndOfFile()
        handle.writeData(data)
        handle.closeFile()
    }

    override fun delete(name: String) {
        files.removeItemAtPath(pathOf(name), error = null)
    }

    private fun pathOf(name: String): String =
        (dir as NSString).stringByAppendingPathComponent(name)

    private fun String.toData(): NSData? =
        (this as NSString).dataUsingEncoding(NSUTF8StringEncoding)

    /**
     * A directory is not a document.
     *
     * `contentsOfDirectoryAtPath:` lists both, and the layer above would try to parse one
     * as CSV. The out-parameter is the only way Foundation answers this question.
     */
    private fun isFile(path: String): Boolean = memScoped {
        val isDirectory = alloc<BooleanVar>()
        files.fileExistsAtPath(path, isDirectory = isDirectory.ptr) && !isDirectory.value
    }

    companion object {

        /**
         * The app's own Documents directory, which is the folder on iOS.
         *
         * Handed to `AppModel.useFolder` once at startup. `DocumentStore` never interprets
         * the string it is given -- a SAF tree URI on Android, a path here -- so nothing
         * above this line has to know which kind it is.
         */
        fun documentsPath(): String =
            NSSearchPathForDirectoriesInDomains(
                directory = NSDocumentDirectory,
                domainMask = NSUserDomainMask,
                expandTilde = true,
            ).filterIsInstance<String>().first()

        /**
         * The same directory as a URL, for the file-sharing keys to point at.
         *
         * Only needed by the app layer; kept here so the path and the URL cannot drift
         * apart into two different answers.
         */
        fun documentsUrl(): NSURL = NSURL.fileURLWithPath(documentsPath(), isDirectory = true)
    }
}
