package app.mytube.engine

import kotlinx.serialization.json.JsonPrimitive
import kotlin.concurrent.Volatile

/**
 * The app's one look outside YouTube: GitHub, for one public file. Nothing about the user is sent.
 *
 * clients.json: the InnerTube clients the player asks for streams. YouTube breaks clients
 * by retiring their versions; with the list fetched here a fix reaches installed apps
 * without a new release. The last good list is kept, and the built-in one is the fallback.
 */
object Remote {
    private const val CLIENTS_URL = "https://raw.githubusercontent.com/biolend83/mytube/android-app/clients.json"

    /** where the last good client list is kept; set by the app */
    @Volatile var clientsFile: okio.Path? = null

    /** the list saved by an earlier check, if any; called once at start */
    fun restoreClients() {
        val text = runCatching { clientsFile?.readTextOrNull() }.getOrNull() ?: return
        runCatching { clients(text) }.getOrNull()?.let { Clients.PLAYERS = it }
        runCatching { web(text) }
    }

    /** fetches the client list; keeps the current one when the file is missing or doesn't make sense */
    suspend fun refreshClients() {
        val text = runCatching { Net.get(CLIENTS_URL) }.getOrNull() ?: return
        val list = runCatching { clients(text) }.getOrNull() ?: return
        Clients.PLAYERS = list
        runCatching { web(text) }
        runCatching { clientsFile?.writeText(text) }
    }

    /**
     * {"web": {"chrome": "160", "year": "2026", "version": "2.20261210.10.00", "pageCl": "...", "pageLabel": "..."}}:
     * the Chrome and web-site set ([Web]), each part optional
     */
    private fun web(text: String) {
        val w = parse(text).at("web").obj ?: return
        fun s(k: String) = w[k]?.str?.takeIf { it.isNotBlank() && it.length < 80 }
        s("chrome")?.takeIf { it.all(Char::isDigit) }?.let { Web.chrome = it }
        s("year")?.takeIf { it.length == 4 && it.all(Char::isDigit) }?.let { Web.year = it }
        s("version")?.let { Web.version = it }
        s("pageCl")?.let { Web.pageCl = it }
        s("pageLabel")?.let { Web.pageLabel = it }
        Clients.WEB = Clients.WEB.copy(version = Web.version, userAgent = Web.ua)
        Clients.MUSIC = Clients.MUSIC.copy(userAgent = Web.ua)
    }

    /**
     * {"players": [{"name": "VISIONOS", "version": "1.02", "id": 101, "userAgent": "...",
     *               "extra": {"deviceMake": "Apple", ...}}, ...]}  (in the order they are tried)
     */
    private fun clients(text: String): List<Client>? {
        val list = parse(text).at("players").arr.mapNotNull { p ->
            Client(
                name = p.at("name").str ?: return@mapNotNull null,
                version = p.at("version").str ?: return@mapNotNull null,
                id = p.at("id").int ?: return@mapNotNull null,
                userAgent = p.at("userAgent").str ?: return@mapNotNull null,
                extra = p.at("extra").obj?.mapValues { (_, v) ->
                    val prim = v as? JsonPrimitive
                    if (prim != null && !prim.isString) prim.content.toIntOrNull() ?: prim.content else v.str ?: ""
                } ?: emptyMap(),
            )
        }
        return list.takeIf { it.isNotEmpty() }
    }
}
