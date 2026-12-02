package com.pepperwood.sitesurvey

import android.app.Application
import com.pepperwood.sitesurvey.data.db.SurveyDatabase
import com.pepperwood.sitesurvey.data.repo.SurveyRepository
import com.pepperwood.sitesurvey.domain.session.SurveySession
import com.pepperwood.sitesurvey.data.settings.SurveySettings
import com.pepperwood.sitesurvey.ui.theme.ThemeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class SurveyApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(application: Application) {
    val session = SurveySession()
    val database: SurveyDatabase = SurveyDatabase.build(application)
    val repository = SurveyRepository(application, database)
    val themeStore = ThemeStore(application)
    val settings = SurveySettings(application)

    init {
        runBlocking(Dispatchers.IO) { repository.seedIfEmpty() }
    }
}
