package com.kmnexus.codexmeter

import android.app.Application
import androidx.work.Configuration
import com.kmnexus.codexmeter.BuildConfig
import com.kmnexus.codexmeter.app.AppContainer
import com.kmnexus.codexmeter.core.i18n.AppLocaleController
import com.kmnexus.codexmeter.domain.account.AccountDeleteUseCase
import com.kmnexus.codexmeter.domain.account.AccountListUseCase
import com.kmnexus.codexmeter.domain.account.AccountRenameUseCase
import com.kmnexus.codexmeter.domain.account.DefaultAccountSelectUseCase
import com.kmnexus.codexmeter.data.currency.ExchangeRateReader
import com.kmnexus.codexmeter.domain.auth.ApiKeyLoginUseCase
import com.kmnexus.codexmeter.domain.auth.SessionLoginUseCase
import com.kmnexus.codexmeter.domain.currency.CurrencyPreferenceReader
import com.kmnexus.codexmeter.domain.currency.CurrencyPreferenceStore
import com.kmnexus.codexmeter.domain.auth.DeviceCodeLoginController
import com.kmnexus.codexmeter.domain.auth.DeviceCodeLoginNotifier
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.settings.DEFAULT_REFRESH_INTERVAL_MINUTES
import com.kmnexus.codexmeter.domain.settings.NotificationPreferenceStore
import com.kmnexus.codexmeter.domain.settings.PrimaryQuotaWindowPreferenceStore
import com.kmnexus.codexmeter.domain.settings.QuotaHistoryClearUseCase
import com.kmnexus.codexmeter.domain.settings.RetentionPreferenceStore
import com.kmnexus.codexmeter.domain.theme.AppearancePreferenceStore
import com.kmnexus.codexmeter.domain.theme.ThemeMode
import com.kmnexus.codexmeter.domain.update.AppUpdateCheckUseCase
import com.kmnexus.codexmeter.domain.update.AppUpdateDownloadUseCase
import com.kmnexus.codexmeter.domain.update.AppUpdateNotifier
import com.kmnexus.codexmeter.domain.update.UpdatePreferenceStore
import com.kmnexus.codexmeter.refresh.ExchangeRateRefresher
import com.kmnexus.codexmeter.refresh.QuotaRefreshDependenciesProvider
import com.kmnexus.codexmeter.refresh.RefreshCoordinator
import com.kmnexus.codexmeter.ui.home.HomeCurrentQuotaStateLoader
import com.kmnexus.codexmeter.ui.home.HomeRefreshUseCase
import com.kmnexus.codexmeter.ui.home.HomeTrendHistoryLoader
import com.kmnexus.codexmeter.refresh.RefreshWorkScheduler
import com.kmnexus.codexmeter.app.NotificationWindowChoicesLoader
import com.kmnexus.codexmeter.ui.account.AccountQuotaAlertEvaluationRequester
import com.kmnexus.codexmeter.ui.settings.SettingsBackgroundRefreshStatusReader
import com.kmnexus.codexmeter.ui.settings.SettingsDiagnosticsReader
import com.kmnexus.codexmeter.update.UpdateCheckDependenciesProvider
import com.kmnexus.codexmeter.update.UpdateCheckWorkScheduler
import com.kmnexus.codexmeter.widget.WidgetQuotaStateLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CodexMeterApp :
    Application(),
    Configuration.Provider,
    QuotaRefreshDependenciesProvider,
    UpdateCheckDependenciesProvider {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val appContainer: AppContainer by lazy {
        AppContainer.create(this)
    }

    override val workManagerConfiguration: Configuration =
        Configuration.Builder().build()

    val meterFeed get() = appContainer.quota.meterFeed

    override val refreshCoordinator: RefreshCoordinator
        get() = appContainer.refresh.refreshCoordinator

    override val exchangeRateRefresher: ExchangeRateRefresher
        get() = appContainer.refresh.exchangeRateRefresher

    val accountListUseCase: AccountListUseCase
        get() = appContainer.accounts.accountListUseCase

    val accountDeleteUseCase: AccountDeleteUseCase
        get() = appContainer.accounts.accountDeleteUseCase

    val defaultAccountSelectUseCase: DefaultAccountSelectUseCase
        get() = appContainer.accounts.defaultAccountSelectUseCase

    val accountRenameUseCase: AccountRenameUseCase
        get() = appContainer.accounts.accountRenameUseCase

    val accountRefreshAllUseCase: com.kmnexus.codexmeter.ui.account.AccountRefreshAllUseCase
        get() = appContainer.accountRefreshAllUseCase

    val accountQuotaAlertEvaluationRequester: AccountQuotaAlertEvaluationRequester
        get() = appContainer.accounts.accountQuotaAlertEvaluationRequester

    val homeCurrentQuotaStateLoader: HomeCurrentQuotaStateLoader
        get() = appContainer.quota.homeCurrentQuotaStateLoader

    val homeRefreshUseCase: HomeRefreshUseCase
        get() = appContainer.quota.homeRefreshUseCase

    val deviceCodeLoginController: DeviceCodeLoginController
        get() = appContainer.login.deviceCodeLoginController

    val deviceCodeLoginControllers: Map<ProviderId, DeviceCodeLoginController>
        get() = appContainer.login.deviceCodeLoginControllers

    val deviceCodeLoginNotifiers: Map<ProviderId, DeviceCodeLoginNotifier>
        get() = appContainer.login.deviceCodeLoginNotifiers

    val deviceCodeLoginNotifier: DeviceCodeLoginNotifier
        get() = appContainer.login.deviceCodeLoginNotifier

    val retentionPreferenceStore: RetentionPreferenceStore
        get() = appContainer.settings.retentionPreferences

    val notificationPreferenceStore: NotificationPreferenceStore
        get() = appContainer.settings.notificationPreferences

    val primaryQuotaWindowPreferenceStore: PrimaryQuotaWindowPreferenceStore
        get() = appContainer.settings.primaryQuotaWindowPreferences

    val quotaHistoryClearUseCase: QuotaHistoryClearUseCase
        get() = appContainer.quota.quotaHistoryClearUseCase

    val homeTrendHistoryLoader: HomeTrendHistoryLoader
        get() = appContainer.quota.homeTrendHistoryLoader

    val backgroundRefreshStatusReader: SettingsBackgroundRefreshStatusReader
        get() = appContainer.refresh.backgroundRefreshStatusReader

    val settingsDiagnosticsReader: SettingsDiagnosticsReader
        get() = appContainer.maintenance.settingsDiagnosticsReader

    val appUpdateChecker: AppUpdateCheckUseCase
        get() = appContainer.maintenance.appUpdateChecker

    val appUpdateDownloader: AppUpdateDownloadUseCase
        get() = appContainer.maintenance.appUpdateDownloader

    override val appUpdateCheck: AppUpdateCheckUseCase
        get() = appContainer.maintenance.appUpdateChecker

    override val updatePreferenceStore: UpdatePreferenceStore
        get() = appContainer.maintenance.updatePreferenceStore

    override val appUpdateNotifier: AppUpdateNotifier
        get() = appContainer.maintenance.appUpdateNotifier

    override val currentVersionName: String
        get() = BuildConfig.VERSION_NAME

    val widgetQuotaStateLoader: WidgetQuotaStateLoader
        get() = appContainer.quota.widgetQuotaStateLoader

    val apiKeyLoginUseCase: SessionLoginUseCase
        get() = appContainer.login.apiKeyLoginUseCase

    val currencyPreferenceReader: CurrencyPreferenceReader
        get() = appContainer.refresh.currencyPreferences

    val currencyPreferenceStore: CurrencyPreferenceStore
        get() = appContainer.refresh.currencyPreferences

    val exchangeRateReader: ExchangeRateReader
        get() = appContainer.refresh.exchangeRateRepository

    val notificationWindowChoicesLoader: NotificationWindowChoicesLoader
        get() = appContainer.settings.notificationWindowChoicesLoader

    val appearancePreferenceStore: AppearancePreferenceStore
        get() = appContainer.settings.appearancePreferences

    val initialThemeMode: ThemeMode
        get() = appContainer.settings.initialThemeMode

    internal val debugFixtureBridge: com.kmnexus.codexmeter.app.DebugFixtureBridge?
        get() = appContainer.debugFixtureBridge

    override fun onCreate() {
        super.onCreate()
        AppLocaleController.ensureFollowsSystemLocale(this)
        appContainer.maintenance.startupMaintenance.start(applicationScope)
        val scheduler = RefreshWorkScheduler.from(this)
        registerRefreshWork(scheduler)
        applicationScope.launch {
            val minutes = runCatching {
                appContainer.settings.notificationPreferences.notificationPreferences().backgroundRefreshIntervalMinutes
            }.getOrDefault(DEFAULT_REFRESH_INTERVAL_MINUTES)
            scheduler.applyIntervalMinutes(minutes)
        }
        val updateScheduler = UpdateCheckWorkScheduler.from(this)
        applicationScope.launch {
            val autoCheck = runCatching {
                appContainer.maintenance.updatePreferenceStore.preferences().autoCheckEnabled
            }.getOrDefault(true)
            updateScheduler.setAutoCheckEnabled(autoCheck)
        }
    }

    override suspend fun activeQuotaRefreshAccounts(): List<ProviderAccount> =
        appContainer.activeQuotaRefreshAccounts()

    companion object {
        fun registerRefreshWork(scheduler: RefreshWorkScheduler) {
            scheduler.schedulePeriodicRefresh()
        }
    }
}
