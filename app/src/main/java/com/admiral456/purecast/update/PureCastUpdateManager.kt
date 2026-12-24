package com.admiral456.purecast.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class PureCastUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val checksumUrl: String,
    val releaseNotes: String,
    val releasePageUrl: String
)

object PureCastUpdateManager {
    private const val RELEASE_API =
        "https://api.github.com/repos/Admiral456/PureCast/releases/latest"
    private const val MANIFEST_ASSET = "PureCast-update.json"
    private const val APK_ASSET = "PureCast.apk"
    private const val CHECKSUM_ASSET = "PureCast.apk.sha256"
    private const val MAX_METADATA_BYTES = 1_048_576L
    private const val MAX_APK_BYTES = 150L * 1024L * 1024L
    private const val APK_MIME = "application/vnd.android.package-archive"

    fun checkForUpdate(
        packageName: String,
        installedVersionCode: Int
    ): PureCastUpdateInfo? {
        val releaseText = try {
            readHttpsText(RELEASE_API, MAX_METADATA_BYTES)
        } catch (error: IOException) {
            // GitHub returns 404 when this repository has not published its first stable release yet.
            if (error.message?.contains("HTTP 404") == true) return null
            throw error
        }
        val release = JSONObject(releaseText)
        val assets = release.optJSONArray("assets")
            ?: throw IOException("GitHub release neobsahuje seznam souborů.")

        val assetUrls = buildMap {
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.isNotBlank() && url.isNotBlank()) put(name, url)
            }
        }
        val manifestUrl = assetUrls[MANIFEST_ASSET]
            ?: throw IOException("Vydání neobsahuje aktualizační manifest PureCast.")
        requireReleaseAssetUrl(manifestUrl)

        val manifest = JSONObject(readHttpsText(manifestUrl, MAX_METADATA_BYTES))
        val manifestPackage = manifest.optString("packageName")
        if (manifestPackage != packageName) {
            throw IOException("Aktualizace není určena pro tuto aplikaci.")
        }

        val versionCode = manifest.optInt("versionCode", -1)
        val versionName = manifest.optString("versionName").trim()
        if (versionCode <= 0 || versionName.isBlank()) {
            throw IOException("Aktualizační manifest neobsahuje platnou verzi.")
        }
        if (!isUpdateAvailable(versionCode, installedVersionCode)) return null

        val apkUrl = assetUrls[manifest.optString("apkAsset", APK_ASSET)]
            ?: throw IOException("Vydání neobsahuje instalační APK.")
        val checksumUrl = assetUrls[manifest.optString("checksumAsset", CHECKSUM_ASSET)]
            ?: throw IOException("Vydání neobsahuje kontrolní SHA-256 soubor.")
        requireReleaseAssetUrl(apkUrl)
        requireReleaseAssetUrl(checksumUrl)

        return PureCastUpdateInfo(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            checksumUrl = checksumUrl,
            releaseNotes = release.optString("body").trim(),
            releasePageUrl = release.optString("html_url")
                .takeIf { it.startsWith("https://github.com/Admiral456/PureCast/releases/") }
                .orEmpty()
        )
    }

    /**
     * Downloads the APK to the app-private cache, checks its SHA-256 digest,
     * package id and signing certificate, then returns the verified file.
     */
    fun downloadAndVerify(context: Context, update: PureCastUpdateInfo): File {
        val directory = File(context.cacheDir, "updates").apply {
            if (!exists() && !mkdirs()) throw IOException("Nepodařilo se vytvořit složku pro aktualizaci.")
        }
        val temporaryFile = File(directory, "PureCast.apk.part")
        val verifiedFile = File(directory, "PureCast.apk")
        temporaryFile.delete()
        verifiedFile.delete()

        try {
            val checksumText = readHttpsText(update.checksumUrl, 4_096L).trim()
            val expectedDigest = parseSha256Checksum(checksumText)
                ?: throw IOException("Kontrolní SHA-256 soubor má neplatný formát.")

            val connection = openGithubAsset(update.apkUrl)
            try {
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    throw IOException("Stažení aktualizace selhalo (HTTP $responseCode).")
                }
                val declaredLength = connection.contentLengthLong
                if (declaredLength > MAX_APK_BYTES) {
                    throw IOException("Instalační APK je nepřiměřeně velké.")
                }

                val digest = MessageDigest.getInstance("SHA-256")
                var downloadedBytes = 0L
                connection.inputStream.use { input ->
                    temporaryFile.outputStream().buffered().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloadedBytes += count
                            if (downloadedBytes > MAX_APK_BYTES) {
                                throw IOException("Stažená APK překročila bezpečnostní limit velikosti.")
                            }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                    }
                }
                if (downloadedBytes == 0L || (declaredLength >= 0L && downloadedBytes != declaredLength)) {
                    throw IOException("Stažená APK je neúplná.")
                }

                val actualDigest = digest.digest().toHex()
                if (!MessageDigest.isEqual(
                        actualDigest.toByteArray(Charsets.US_ASCII),
                        expectedDigest.toByteArray(Charsets.US_ASCII)
                    )
                ) {
                    throw IOException("SHA-256 kontrola aktualizace nesouhlasí. Soubor byl odmítnut.")
                }
            } finally {
                connection.disconnect()
            }

            if (!temporaryFile.renameTo(verifiedFile)) {
                throw IOException("Ověřenou APK se nepodařilo bezpečně uložit.")
            }
            verifyPackageAndSigner(context, verifiedFile, update)
            return verifiedFile
        } catch (error: Exception) {
            temporaryFile.delete()
            verifiedFile.delete()
            throw error
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun launchInstaller(context: Context, apkFile: File) {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            throw IOException("Ověřený instalační soubor už není dostupný.")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.updates",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun verifyPackageAndSigner(context: Context, apkFile: File, update: PureCastUpdateInfo) {
        val packageManager = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo = packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: throw IOException("Android nedokázal přečíst instalační APK.")
        if (archiveInfo.packageName != context.packageName) {
            throw IOException("Stažená APK patří jiné aplikaci.")
        }
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            archiveInfo.versionCode.toLong()
        }
        if (archiveVersionCode != update.versionCode.toLong() ||
            archiveInfo.versionName != update.versionName
        ) {
            throw IOException("Verze uvnitř APK nesouhlasí s aktualizačním manifestem.")
        }

        val installedInfo = packageManager.getPackageInfo(context.packageName, flags)
        val installedSigners = signerFingerprints(installedInfo)
        val updateSigners = signerFingerprints(archiveInfo)
        if (installedSigners.isEmpty() || installedSigners != updateSigners) {
            throw IOException(
                "Podpis aktualizace se neshoduje s nainstalovaným PureCast. " +
                    "Instalace byla zablokována; ověř, že používáš oficiální stabilní sestavení."
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun signerFingerprints(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return emptySet()

        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .toHex()
        }.toSet()
    }

    private fun readHttpsText(url: String, maxBytes: Long): String {
        val connection = openGithubAsset(url)
        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IOException("GitHub nevrátil aktualizační soubor (HTTP $responseCode).")
            }
            val declaredLength = connection.contentLengthLong
            if (declaredLength > maxBytes) throw IOException("Aktualizační metadata jsou příliš velká.")

            val bytes = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8_192)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) throw IOException("Aktualizační metadata překročila limit.")
                    bytes.write(buffer, 0, count)
                }
            }
            return bytes.toString(Charsets.UTF_8.name())
        } finally {
            connection.disconnect()
        }
    }

    private fun openGithubAsset(url: String): HttpsURLConnection {
        val isReleaseApi = url == RELEASE_API
        if (isReleaseApi) {
            val apiUri = URI(url)
            if (apiUri.scheme != "https" || apiUri.host != "api.github.com" ||
                apiUri.path != "/repos/Admiral456/PureCast/releases/latest" ||
                apiUri.userInfo != null || apiUri.port !in -1..65535
            ) throw IOException("Neplatný zdroj aktualizačních metadat.")
        } else {
            requireReleaseAssetUrl(url)
        }

        var current = URI(url)
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            val host = current.host?.lowercase().orEmpty()
            val validHost = if (isReleaseApi) {
                host == "api.github.com"
            } else if (redirectCount == 0) {
                host == "github.com" && current.path.startsWith("/Admiral456/PureCast/releases/download/")
            } else {
                isAllowedRedirectHost(host)
            }
            if (current.scheme != "https" || !validHost || current.userInfo != null ||
                current.port !in -1..65535 || (current.port != -1 && current.port != 443)
            ) throw IOException("Přesměrování aktualizace vede na nepovolený server.")

            val connection = URL(current.toString()).openConnection() as? HttpsURLConnection
                ?: throw IOException("Aktualizace musí být stažena přes HTTPS.")
            connection.connectTimeout = 12_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "PureCast-Android-Updater")
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("Cache-Control", "no-cache")

            val code = try {
                connection.responseCode
            } catch (error: Exception) {
                connection.disconnect()
                throw error
            }
            if (code !in REDIRECT_CODES) return connection

            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank() || redirectCount >= MAX_REDIRECTS) {
                throw IOException("Aktualizace obsahuje neplatné nebo příliš dlouhé přesměrování.")
            }
            current = try {
                current.resolve(location)
            } catch (error: Exception) {
                throw IOException("Odkaz přesměrování aktualizace není platný.", error)
            }
            // The API endpoint must never redirect metadata requests to a third-party host.
            if (isReleaseApi && current.host?.equals("api.github.com", true) != true) {
                throw IOException("Zdroj aktualizačních metadat přesměroval na nepovolený server.")
            }
        }
        throw IOException("Aktualizaci se nepodařilo bezpečně přesměrovat.")
    }

    internal fun isAllowedRedirectHost(host: String): Boolean =
        host.lowercase() in ALLOWED_ASSET_REDIRECT_HOSTS

    private fun requireReleaseAssetUrl(value: String) {
        val uri = try {
            URI(value)
        } catch (_: Exception) {
            throw IOException("Odkaz na aktualizaci není platná URL.")
        }
        if (uri.scheme != "https" || uri.host != "github.com" ||
            !uri.path.startsWith("/Admiral456/PureCast/releases/download/") ||
            uri.userInfo != null || uri.query != null || uri.fragment != null
        ) {
            throw IOException("Aktualizace pochází z nepovoleného zdroje.")
        }
    }

    internal fun isUpdateAvailable(updateVersionCode: Int, installedVersionCode: Int): Boolean =
        updateVersionCode > installedVersionCode

    internal fun parseSha256Checksum(value: String): String? =
        CHECKSUM_PATTERN.find(value.trim())?.groupValues?.get(1)?.lowercase()

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private const val MAX_REDIRECTS = 5
    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    private val ALLOWED_ASSET_REDIRECT_HOSTS = setOf(
        "release-assets.githubusercontent.com",
        "objects.githubusercontent.com",
        "github-production-release-asset-2e65be.s3.amazonaws.com"
    )
    private val CHECKSUM_PATTERN = Regex("^([A-Fa-f0-9]{64})(?:\\s+.*)?$")
}
