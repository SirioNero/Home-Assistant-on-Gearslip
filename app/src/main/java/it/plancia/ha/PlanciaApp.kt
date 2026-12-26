package it.plancia.ha

import android.app.Application
import it.plancia.ha.data.HaRepository
import it.plancia.ha.data.Settings
import it.plancia.ha.door.AndroidPhone
import it.plancia.ha.door.House
import it.plancia.ha.door.Shelf
import java.io.File

class PlanciaApp : Application() {
    val settings: Settings by lazy { Settings(this) }
    val repo: HaRepository by lazy { HaRepository(settings) }

    /** La porta per la ricerca di myGlass (vedi door/Door.kt). Spenta finché non la si accende nella schermata. */
    val house: House by lazy { House(AndroidPhone(this, settings), Shelf(cacheDir, File(noBackupFilesDir, "myglass"))) }
}
