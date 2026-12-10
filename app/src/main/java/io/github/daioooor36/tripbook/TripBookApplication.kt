package io.github.daioooor36.tripbook

import android.app.Application
import io.github.daioooor36.tripbook.data.AppDatabase
import io.github.daioooor36.tripbook.data.Repository

class TripBookApplication : Application() {
    val repository: Repository by lazy { Repository(AppDatabase.create(this).tripDao()) }
}
