package com.lordoftheepgs.core.data

import android.content.Context
import com.lordoftheepgs.core.ingest.HttpFetcher

/** Process-wide wiring of the data layer, built on first use. */
class DataGraph private constructor(context: Context) {
    private val appContext = context.applicationContext

    val fetcher: HttpFetcher by lazy { defaultFetcher() }
    val database: GuideDatabase by lazy { GuideDatabase.create(appContext) }
    val vault: CredentialVault by lazy { CredentialVault(appContext) }
    val guideStore: GuideStore by lazy { GuideStore(database) }
    val guideRepository: GuideRepository by lazy { GuideRepository(database) }
    val sourceRepository: SourceRepository by lazy { SourceRepository(database, vault, fetcher) }
    val rulesRepository: RulesRepository by lazy { RulesRepository(database) }
    val searchHistory: SearchHistory by lazy { SearchHistory(appContext) }
    val dvrRepository: DvrRepository by lazy { DvrRepository(database) }
    val playUrlResolver: PlayUrlResolver by lazy { PlayUrlResolver(database, vault) }
    val vodRepository: VodRepository by lazy { VodRepository(database, vault, fetcher, appContext.cacheDir) }
    val shortEpgRepository: ShortEpgRepository by lazy { ShortEpgRepository(database, vault, fetcher) }
    val syncRunner: SyncRunner by lazy { SyncRunner(database, vault, guideRepository, fetcher) }
    val channelEditor: ChannelEditor by lazy { ChannelEditor(database, syncRunner) }
    val wizardController: WizardController by lazy { WizardController(database, syncRunner) }
    val backupManager: BackupManager by lazy { BackupManager(database, vault, sourceRepository) }
    val updateChecker: UpdateChecker by lazy { UpdateChecker(database, fetcher) }
    val crashLog: CrashLog by lazy { CrashLog(appContext) }

    companion object {
        @Volatile private var instance: DataGraph? = null

        fun get(context: Context): DataGraph =
            instance ?: synchronized(this) { instance ?: DataGraph(context).also { instance = it } }
    }
}
