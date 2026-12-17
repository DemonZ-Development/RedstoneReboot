use crate::backend::BackendManager;
use crate::config::PluginConfig;
use crate::history::RestartHistory;
use crate::schedule::RestartScheduleCalculator;
use chrono::{DateTime, Datelike, NaiveDate, Utc};
use chrono_tz::Tz;
use std::collections::HashSet;
use std::sync::{Arc, Mutex, RwLock};

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum RestartReason {
    Scheduled,
    Manual,
    ScheduledApi,
    Emergency,
    Custom(String),
}

impl RestartReason {
    pub fn display_name(&self) -> &str {
        match self {
            Self::Scheduled => "Scheduled",
            Self::Manual => "Manual",
            Self::ScheduledApi => "API Scheduled",
            Self::Emergency => "Emergency",
            Self::Custom(name) => name.as_str(),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SeasonalEventKind {
    Halloween,
    ValentinesDay,
    AprilFools,
    MinecraftAnniversary,
    SummerSolstice,
    Christmas,
    NewYear,
}

impl SeasonalEventKind {
    pub fn festival_date(self, year: i32) -> NaiveDate {
        match self {
            Self::Halloween => NaiveDate::from_ymd_opt(year, 10, 31).unwrap(),
            Self::ValentinesDay => NaiveDate::from_ymd_opt(year, 2, 14).unwrap(),
            Self::AprilFools => NaiveDate::from_ymd_opt(year, 4, 1).unwrap(),
            Self::MinecraftAnniversary => NaiveDate::from_ymd_opt(year, 5, 17).unwrap(),
            Self::SummerSolstice => NaiveDate::from_ymd_opt(year, 6, 21).unwrap(),
            Self::Christmas => NaiveDate::from_ymd_opt(year, 12, 25).unwrap(),
            Self::NewYear => NaiveDate::from_ymd_opt(year, 1, 1).unwrap(),
        }
    }

    pub fn greeting(self) -> &'static str {
        match self {
            Self::Halloween => "Happy Halloween!",
            Self::ValentinesDay => "Happy Valentine's Day!",
            Self::AprilFools => "Happy April Fools' Day!",
            Self::MinecraftAnniversary => "Happy Minecraft Anniversary!",
            Self::SummerSolstice => "Happy Summer Solstice!",
            Self::Christmas => "Merry Christmas!",
            Self::NewYear => "Happy New Year!",
        }
    }

    pub fn styled_greeting(self) -> &'static str {
        match self {
            Self::Halloween => "§6§lHappy Halloween! §7Stay spooky, stay saved.",
            Self::ValentinesDay => {
                "§d§lHappy Valentine's Day! §7Share the love, save the world first."
            }
            Self::AprilFools => "§e§lHappy April Fools' Day! §7No fake restarts here.",
            Self::MinecraftAnniversary => {
                "§a§lHappy Minecraft Anniversary! §7Thanks for building with us."
            }
            Self::SummerSolstice => "§6§lHappy Summer Solstice! §7Long day, smooth restarts.",
            Self::Christmas => "§a§lMerry Christmas! §7Hope your worlds stay cozy.",
            Self::NewYear => "§e§lHappy New Year! §7Thanks for another great year.",
        }
    }

    pub fn display_name(self) -> &'static str {
        match self {
            Self::Halloween => "Halloween",
            Self::ValentinesDay => "Valentine's Day",
            Self::AprilFools => "April Fools' Day",
            Self::MinecraftAnniversary => "Minecraft Anniversary",
            Self::SummerSolstice => "Summer Solstice",
            Self::Christmas => "Christmas",
            Self::NewYear => "New Year",
        }
    }

    pub fn name(self) -> &'static str {
        match self {
            Self::Halloween => "HALLOWEEN",
            Self::ValentinesDay => "VALENTINES_DAY",
            Self::AprilFools => "APRIL_FOOLS",
            Self::MinecraftAnniversary => "MINECRAFT_ANNIVERSARY",
            Self::SummerSolstice => "SUMMER_SOLSTICE",
            Self::Christmas => "CHRISTMAS",
            Self::NewYear => "NEW_YEAR",
        }
    }

    pub fn is_festival_day(self, date: NaiveDate) -> bool {
        date == self.festival_date(date.year())
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SeasonalCelebrationKind {
    Christmas,
    NewYear,
}

#[derive(Debug, Clone, PartialEq)]
pub enum TickAction {
    None,
    WarningAlert {
        seconds_remaining: u32,
        reason: RestartReason,
        initiator: String,
    },
    ExecuteShutdown {
        reason: RestartReason,
        initiator: String,
    },
    FestivalPostponed {
        event: SeasonalEventKind,
        delay_minutes: u32,
        reason: RestartReason,
        initiator: String,
    },
    SeasonalConsole {
        message: String,
    },
    SeasonalCountdown {
        seconds_remaining: u32,
    },
    SeasonalCelebration {
        kind: SeasonalCelebrationKind,
        greeting: String,
        command: Option<String>,
        fireworks: bool,
        review: Option<String>,
    },
}

#[derive(Debug, Clone)]
pub struct ManagerStatus {
    pub is_restart_in_progress: bool,
    pub seconds_remaining: i64,
    pub reason: Option<RestartReason>,
    pub initiator: Option<String>,
    pub next_scheduled: Option<DateTime<Tz>>,
    pub timezone: String,
    pub seasonal_event: Option<String>,
    pub festival_postponed_restart: bool,
}

struct RestartState {
    is_in_progress: bool,
    seconds_remaining: i64,
    current_reason: RestartReason,
    initiator: String,
    next_scheduled_restart: Option<DateTime<Tz>>,
    festival_postpone_applied_date: Option<NaiveDate>,
    festival_postponed_restart: bool,
    announced_halloween_year: i32,
    last_halloween_console_date: Option<NaiveDate>,
    greeted_halloween_year: i32,
    greeted_halloween_players: HashSet<String>,
    last_fixed_event_console_date: Option<NaiveDate>,
    announced_fixed_event: Option<(SeasonalEventKind, i32)>,
    last_christmas_advent_date: Option<NaiveDate>,
    announced_christmas_year: i32,
    last_new_year_console_date: Option<NaiveDate>,
    celebrated_new_year_year: i32,
    new_year_countdown_last_second: Option<i64>,
}

pub struct RestartManager {
    config: Arc<RwLock<PluginConfig>>,
    history: Arc<Mutex<RestartHistory>>,
    state: Arc<Mutex<RestartState>>,
    backend: Arc<RwLock<BackendManager>>,
    time_provider: Arc<dyn Fn() -> DateTime<Utc> + Send + Sync>,
}

impl RestartManager {
    pub fn new(config: PluginConfig, history: RestartHistory, backend: BackendManager) -> Self {
        Self::with_time_provider(config, history, backend, Arc::new(Utc::now))
    }

    pub fn with_time_provider(
        config: PluginConfig,
        history: RestartHistory,
        backend: BackendManager,
        time_provider: Arc<dyn Fn() -> DateTime<Utc> + Send + Sync>,
    ) -> Self {
        let initial_tz =
            RestartScheduleCalculator::resolve_timezone(&config.scheduled_restarts.timezone);
        let now = time_provider().with_timezone(&initial_tz);
        let festival_postpone_applied_date =
            if history.has_festival_postponed_on(now.date_naive(), &initial_tz) {
                Some(now.date_naive())
            } else {
                None
            };

        let next_scheduled = if config.scheduled_restarts.enabled {
            RestartScheduleCalculator::calculate_next_restart(
                now,
                &config.scheduled_restarts.times,
                &config.scheduled_restarts.days,
            )
        } else {
            None
        };

        let state = RestartState {
            is_in_progress: false,
            seconds_remaining: -1,
            current_reason: RestartReason::Scheduled,
            initiator: "System".to_string(),
            next_scheduled_restart: next_scheduled,
            festival_postpone_applied_date,
            festival_postponed_restart: false,
            announced_halloween_year: -1,
            last_halloween_console_date: None,
            greeted_halloween_year: -1,
            greeted_halloween_players: HashSet::new(),
            last_fixed_event_console_date: None,
            announced_fixed_event: None,
            last_christmas_advent_date: None,
            announced_christmas_year: -1,
            last_new_year_console_date: None,
            celebrated_new_year_year: -1,
            new_year_countdown_last_second: None,
        };

        Self {
            config: Arc::new(RwLock::new(config)),
            history: Arc::new(Mutex::new(history)),
            state: Arc::new(Mutex::new(state)),
            backend: Arc::new(RwLock::new(backend)),
            time_provider,
        }
    }

    pub fn schedule_restart(
        &self,
        delay_seconds: u32,
        reason: RestartReason,
        initiator: &str,
    ) -> bool {
        let mut state = self.state.lock().unwrap();

        if state.is_in_progress
            && state.seconds_remaining >= 0
            && (state.seconds_remaining as u32) <= delay_seconds
        {
            return false;
        }

        let delay_clamped = delay_seconds.min(63072000);
        state.festival_postponed_restart = false;
        state.is_in_progress = true;
        state.seconds_remaining = delay_clamped as i64;
        state.current_reason = reason.clone();
        state.initiator = initiator.to_string();

        let _ = self
            .history
            .lock()
            .unwrap()
            .record("SCHEDULED", reason.display_name(), initiator);

        true
    }

    pub fn perform_immediate_restart(&self, reason: RestartReason, initiator: &str) {
        let mut state = self.state.lock().unwrap();
        state.festival_postponed_restart = false;
        state.is_in_progress = true;
        state.seconds_remaining = 0;
        state.current_reason = reason.clone();
        state.initiator = initiator.to_string();

        let _ = self
            .history
            .lock()
            .unwrap()
            .record("IMMEDIATE", reason.display_name(), initiator);
    }

    pub fn cancel_restart(&self, cancelled_by: &str) -> bool {
        let mut state = self.state.lock().unwrap();
        if !state.is_in_progress {
            return false;
        }

        state.is_in_progress = false;
        state.seconds_remaining = -1;
        state.festival_postponed_restart = false;

        let _ = self
            .history
            .lock()
            .unwrap()
            .record("CANCELLED", "Cancelled", cancelled_by);

        true
    }

    pub fn tick(&self) -> TickAction {
        let cfg = self.config.read().unwrap().clone();
        let mut state = self.state.lock().unwrap();
        let tz = RestartScheduleCalculator::resolve_timezone(&cfg.scheduled_restarts.timezone);
        let now_utc = (self.time_provider)();
        let now = now_utc.with_timezone(&tz);

        if state.is_in_progress {
            let remaining = state.seconds_remaining;

            if remaining <= 0 {
                let reason = state.current_reason.clone();
                let initiator = state.initiator.clone();
                if let Some(action) =
                    self.try_festival_postpone(&cfg, now_utc, now, &mut state, &reason, &initiator)
                {
                    return action;
                }
                state.is_in_progress = false;
                state.seconds_remaining = -1;
                state.festival_postponed_restart = false;
                let _ = self.history.lock().unwrap().record_at(
                    now_utc,
                    "EXECUTED",
                    reason.display_name(),
                    &initiator,
                );
                return TickAction::ExecuteShutdown { reason, initiator };
            }

            let u_rem = remaining as u32;
            let should_alert = cfg.alerts.enabled && cfg.alerts.warning_times.contains(&u_rem);
            state.seconds_remaining -= 1;

            if should_alert {
                return TickAction::WarningAlert {
                    seconds_remaining: u_rem,
                    reason: state.current_reason.clone(),
                    initiator: state.initiator.clone(),
                };
            }

            return TickAction::None;
        }

        if let Some(action) = self.seasonal_tick_action(&cfg, now, &mut state) {
            return action;
        }

        if !cfg.scheduled_restarts.enabled {
            return TickAction::None;
        }

        if state.next_scheduled_restart.is_none() {
            state.next_scheduled_restart = RestartScheduleCalculator::calculate_next_restart(
                now,
                &cfg.scheduled_restarts.times,
                &cfg.scheduled_restarts.days,
            );
        }

        if let Some(target) = state.next_scheduled_restart {
            let diff_seconds = (target - now).num_seconds();
            let warn_threshold = cfg.scheduled_restarts.warning_time as i64;

            if diff_seconds <= warn_threshold {
                let countdown_seconds = diff_seconds.max(0) as u32;
                state.is_in_progress = true;
                state.seconds_remaining = countdown_seconds as i64;
                state.current_reason = RestartReason::Scheduled;
                state.initiator = "Scheduled System".to_string();

                let _ = self.history.lock().unwrap().record(
                    "SCHEDULED",
                    RestartReason::Scheduled.display_name(),
                    "Scheduled System",
                );

                let next_search = target + chrono::Duration::seconds(1);
                state.next_scheduled_restart = RestartScheduleCalculator::calculate_next_restart(
                    next_search,
                    &cfg.scheduled_restarts.times,
                    &cfg.scheduled_restarts.days,
                );

                if countdown_seconds == 0 {
                    if let Some(action) = self.try_festival_postpone(
                        &cfg,
                        now_utc,
                        now,
                        &mut state,
                        &RestartReason::Scheduled,
                        "Scheduled System",
                    ) {
                        return action;
                    }
                    state.is_in_progress = false;
                    state.seconds_remaining = -1;
                    state.festival_postponed_restart = false;
                    let _ = self.history.lock().unwrap().record_at(
                        now_utc,
                        "EXECUTED",
                        RestartReason::Scheduled.display_name(),
                        "Scheduled System",
                    );
                    return TickAction::ExecuteShutdown {
                        reason: RestartReason::Scheduled,
                        initiator: "Scheduled System".to_string(),
                    };
                }

                state.seconds_remaining -= 1;

                if cfg.alerts.enabled && cfg.alerts.warning_times.contains(&countdown_seconds) {
                    return TickAction::WarningAlert {
                        seconds_remaining: countdown_seconds,
                        reason: RestartReason::Scheduled,
                        initiator: "Scheduled System".to_string(),
                    };
                }
            }
        }

        TickAction::None
    }

    pub fn recalculate_next_restart(&self) {
        let cfg = self.config.read().unwrap().clone();
        let mut state = self.state.lock().unwrap();

        if !cfg.scheduled_restarts.enabled {
            state.next_scheduled_restart = None;
            return;
        }

        let tz = RestartScheduleCalculator::resolve_timezone(&cfg.scheduled_restarts.timezone);
        let now = (self.time_provider)().with_timezone(&tz);

        state.next_scheduled_restart = RestartScheduleCalculator::calculate_next_restart(
            now,
            &cfg.scheduled_restarts.times,
            &cfg.scheduled_restarts.days,
        );
    }

    pub fn reload(&self, new_config: PluginConfig) {
        let data_folder = self.backend.read().unwrap().data_folder().to_path_buf();
        let history_path = new_config.resolve_history_path(&data_folder);
        let new_backend = BackendManager::new(&new_config.backend, data_folder);
        *self.backend.write().unwrap() = new_backend;
        self.history.lock().unwrap().set_log_file(history_path);
        {
            let mut cfg_lock = self.config.write().unwrap();
            *cfg_lock = new_config;
        }
        self.recalculate_next_restart();
    }

    pub fn status(&self) -> ManagerStatus {
        let cfg = self.config.read().unwrap();
        let state = self.state.lock().unwrap();
        let tz = RestartScheduleCalculator::resolve_timezone(&cfg.scheduled_restarts.timezone);
        let seasonal_event =
            active_seasonal_event(&cfg, (self.time_provider)().with_timezone(&tz).date_naive())
                .map(|event| event.name().to_string());

        ManagerStatus {
            is_restart_in_progress: state.is_in_progress,
            seconds_remaining: state.seconds_remaining,
            reason: if state.is_in_progress {
                Some(state.current_reason.clone())
            } else {
                None
            },
            initiator: if state.is_in_progress {
                Some(state.initiator.clone())
            } else {
                None
            },
            next_scheduled: state.next_scheduled_restart,
            timezone: cfg.scheduled_restarts.timezone.clone(),
            seasonal_event,
            festival_postponed_restart: state.festival_postponed_restart,
        }
    }

    pub fn seasonal_greeting(&self, player_id: &str, admin: bool) -> Option<String> {
        let cfg = self.config.read().unwrap().clone();
        if !cfg.seasonal.enabled {
            return None;
        }
        let mode = cfg.seasonal.greeting.trim().to_ascii_lowercase();
        if mode == "none" || (mode != "all" && !admin) {
            return None;
        }

        let tz = RestartScheduleCalculator::resolve_timezone(&cfg.scheduled_restarts.timezone);
        let date = (self.time_provider)().with_timezone(&tz).date_naive();
        let event = active_seasonal_event(&cfg, date)?;
        if !event.is_festival_day(date) {
            return None;
        }

        if event == SeasonalEventKind::Halloween {
            let mut state = self.state.lock().unwrap();
            if state.greeted_halloween_year != date.year() {
                state.greeted_halloween_year = date.year();
                state.greeted_halloween_players.clear();
            }
            if !state
                .greeted_halloween_players
                .insert(player_id.to_string())
            {
                return None;
            }
        }

        Some(event.styled_greeting().to_string())
    }

    pub fn seasonal_countdown_line(&self) -> Option<String> {
        let cfg = self.config.read().unwrap().clone();
        let tz = RestartScheduleCalculator::resolve_timezone(&cfg.scheduled_restarts.timezone);
        let date = (self.time_provider)().with_timezone(&tz).date_naive();
        let event = active_seasonal_event(&cfg, date)?;
        let days = days_until_festival(event, date);
        if days <= 0 {
            Some(format!("{} is today!", event.display_name()))
        } else {
            Some(format!(
                "{} in {} day{}!",
                event.display_name(),
                days,
                if days == 1 { "" } else { "s" }
            ))
        }
    }

    pub fn is_christmas_bell_active(&self) -> bool {
        let cfg = self.config.read().unwrap().clone();
        if !cfg.seasonal.enabled
            || !cfg.seasonal.christmas.enabled
            || !cfg.seasonal.christmas.bell_on_countdown
        {
            return false;
        }
        let tz = RestartScheduleCalculator::resolve_timezone(&cfg.scheduled_restarts.timezone);
        let date = (self.time_provider)().with_timezone(&tz).date_naive();
        is_christmas_season(date)
    }

    fn seasonal_tick_action(
        &self,
        cfg: &PluginConfig,
        now: DateTime<Tz>,
        state: &mut RestartState,
    ) -> Option<TickAction> {
        if !cfg.seasonal.enabled {
            return None;
        }
        let date = now.date_naive();

        if cfg.seasonal.halloween.enabled
            && ((date.month() == 9 && date.day() == 30) || date.month() == 10)
        {
            if date.day() == 31 {
                if state.announced_halloween_year != date.year() {
                    state.announced_halloween_year = date.year();
                    return Some(TickAction::SeasonalConsole {
                        message: SeasonalEventKind::Halloween.greeting().to_string(),
                    });
                }
            } else if state.last_halloween_console_date != Some(date) {
                state.last_halloween_console_date = Some(date);
                let days = days_until_festival(SeasonalEventKind::Halloween, date);
                return Some(TickAction::SeasonalConsole {
                    message: format!(
                        "Halloween in {} day{}!",
                        days,
                        if days == 1 { "" } else { "s" }
                    ),
                });
            }
        }

        for kind in [
            SeasonalEventKind::ValentinesDay,
            SeasonalEventKind::AprilFools,
            SeasonalEventKind::MinecraftAnniversary,
            SeasonalEventKind::SummerSolstice,
        ] {
            if !seasonal_event_enabled(cfg, kind) || active_seasonal_event(cfg, date) != Some(kind)
            {
                continue;
            }
            if kind.is_festival_day(date) {
                if state.announced_fixed_event != Some((kind, date.year())) {
                    state.announced_fixed_event = Some((kind, date.year()));
                    return Some(TickAction::SeasonalConsole {
                        message: kind.greeting().to_string(),
                    });
                }
            } else if state.last_fixed_event_console_date != Some(date) {
                state.last_fixed_event_console_date = Some(date);
                let days = days_until_festival(kind, date);
                return Some(TickAction::SeasonalConsole {
                    message: format!(
                        "{} in {} day{}!",
                        kind.display_name(),
                        days,
                        if days == 1 { "" } else { "s" }
                    ),
                });
            }
        }

        if cfg.seasonal.christmas.enabled {
            let day = date.day();
            let days_until_christmas = days_until_festival(SeasonalEventKind::Christmas, date);
            if cfg.seasonal.christmas.advent_messages
                && (1..=30).contains(&days_until_christmas)
                && state.last_christmas_advent_date != Some(date)
            {
                state.last_christmas_advent_date = Some(date);
                let days = days_until_christmas;
                return Some(TickAction::SeasonalConsole {
                    message: format!(
                        "Christmas in {} day{}!",
                        days,
                        if days == 1 { "" } else { "s" }
                    ),
                });
            }
            if date.month() == 12 && day == 25 && state.announced_christmas_year != date.year() {
                state.announced_christmas_year = date.year();
                let command = cfg.seasonal.christmas.day_command.trim();
                return Some(TickAction::SeasonalCelebration {
                    kind: SeasonalCelebrationKind::Christmas,
                    greeting: SeasonalEventKind::Christmas.greeting().to_string(),
                    command: if command.is_empty() {
                        None
                    } else {
                        Some(command.trim_start_matches('/').to_string())
                    },
                    fireworks: false,
                    review: None,
                });
            }
        }

        if cfg.seasonal.new_year.enabled {
            if date.month() == 12
                && (1..=30).contains(&date.day())
                && state.last_new_year_console_date != Some(date)
            {
                state.last_new_year_console_date = Some(date);
                let days = days_until_festival(SeasonalEventKind::NewYear, date);
                return Some(TickAction::SeasonalConsole {
                    message: format!(
                        "New Year in {} day{}!",
                        days,
                        if days == 1 { "" } else { "s" }
                    ),
                });
            }
            if date.month() == 12 && date.day() == 31 {
                let countdown = cfg.seasonal.new_year.countdown_seconds as i64;
                let midnight = now
                    .date_naive()
                    .succ_opt()?
                    .and_hms_opt(0, 0, 0)?
                    .and_local_timezone(now.timezone())
                    .single()?;
                let remaining = (midnight - now).num_seconds();
                if countdown > 0
                    && remaining > 0
                    && remaining <= countdown
                    && state.new_year_countdown_last_second != Some(remaining)
                {
                    state.new_year_countdown_last_second = Some(remaining);
                    return Some(TickAction::SeasonalCountdown {
                        seconds_remaining: remaining as u32,
                    });
                }
            }
            if date.month() == 1 && date.day() == 1 && state.celebrated_new_year_year != date.year()
            {
                state.celebrated_new_year_year = date.year();
                let review = if cfg.seasonal.new_year.year_in_review {
                    Some(self.history.lock().unwrap().summarize_year(date.year() - 1))
                } else {
                    None
                };
                return Some(TickAction::SeasonalCelebration {
                    kind: SeasonalCelebrationKind::NewYear,
                    greeting: SeasonalEventKind::NewYear.greeting().to_string(),
                    command: None,
                    fireworks: cfg.seasonal.new_year.fireworks_for_admins,
                    review,
                });
            }
        }

        None
    }

    fn try_festival_postpone(
        &self,
        cfg: &PluginConfig,
        now_utc: DateTime<Utc>,
        now: DateTime<Tz>,
        state: &mut RestartState,
        reason: &RestartReason,
        initiator: &str,
    ) -> Option<TickAction> {
        if !cfg.seasonal.enabled
            || !cfg.seasonal.festival_postpone.enabled
            || *reason != RestartReason::Scheduled
            || state.festival_postponed_restart
        {
            return None;
        }

        let date = now.date_naive();
        let event = festival_event(date)?;
        if !seasonal_event_enabled(cfg, event) {
            return None;
        }
        let apply_all = cfg
            .seasonal
            .festival_postpone
            .apply_to
            .trim()
            .eq_ignore_ascii_case("all");
        if !apply_all
            && (state.festival_postpone_applied_date == Some(date)
                || self
                    .history
                    .lock()
                    .unwrap()
                    .has_festival_postponed_on(date, &now.timezone()))
        {
            state.festival_postpone_applied_date = Some(date);
            return None;
        }

        let delay_minutes = cfg.seasonal.festival_postpone.minutes.clamp(1, 1440);
        state.is_in_progress = true;
        state.seconds_remaining = (delay_minutes * 60) as i64;
        state.current_reason = RestartReason::Scheduled;
        state.initiator = "Festival System".to_string();
        state.festival_postponed_restart = true;
        state.festival_postpone_applied_date = Some(date);

        let _ = self.history.lock().unwrap().record_at(
            now_utc,
            "FESTIVAL_POSTPONED",
            reason.display_name(),
            initiator,
        );

        Some(TickAction::FestivalPostponed {
            event,
            delay_minutes,
            reason: reason.clone(),
            initiator: initiator.to_string(),
        })
    }

    pub fn backend(&self) -> Arc<RwLock<BackendManager>> {
        Arc::clone(&self.backend)
    }

    pub fn backend_summary(&self) -> String {
        self.backend.read().unwrap().summary()
    }

    pub fn config(&self) -> Arc<RwLock<PluginConfig>> {
        Arc::clone(&self.config)
    }

    pub fn history(&self) -> Arc<Mutex<RestartHistory>> {
        Arc::clone(&self.history)
    }
}

fn seasonal_event_enabled(cfg: &PluginConfig, event: SeasonalEventKind) -> bool {
    match event {
        SeasonalEventKind::Halloween => cfg.seasonal.halloween.enabled,
        SeasonalEventKind::ValentinesDay => cfg.seasonal.valentines_day.enabled,
        SeasonalEventKind::AprilFools => cfg.seasonal.april_fools.enabled,
        SeasonalEventKind::MinecraftAnniversary => cfg.seasonal.minecraft_anniversary.enabled,
        SeasonalEventKind::SummerSolstice => cfg.seasonal.summer_solstice.enabled,
        SeasonalEventKind::Christmas => cfg.seasonal.christmas.enabled,
        SeasonalEventKind::NewYear => cfg.seasonal.new_year.enabled,
    }
}

fn active_seasonal_event(cfg: &PluginConfig, date: NaiveDate) -> Option<SeasonalEventKind> {
    let event = if (date.month() == 9 && date.day() == 30) || date.month() == 10 {
        SeasonalEventKind::Halloween
    } else if (date.month() == 1 && date.day() >= 14) || (date.month() == 2 && date.day() <= 14) {
        SeasonalEventKind::ValentinesDay
    } else if (date.month() == 3 && date.day() >= 1) || (date.month() == 4 && date.day() == 1) {
        SeasonalEventKind::AprilFools
    } else if (date.month() == 4 && date.day() >= 17) || (date.month() == 5 && date.day() <= 17) {
        SeasonalEventKind::MinecraftAnniversary
    } else if (date.month() == 5 && date.day() >= 21) || (date.month() == 6 && date.day() <= 21) {
        SeasonalEventKind::SummerSolstice
    } else if (date.month() == 11 && date.day() >= 25) || (date.month() == 12 && date.day() <= 26) {
        SeasonalEventKind::Christmas
    } else if date.month() == 12 || (date.month() == 1 && date.day() == 1) {
        SeasonalEventKind::NewYear
    } else {
        return None;
    };
    seasonal_event_enabled(cfg, event).then_some(event)
}

fn days_until_festival(event: SeasonalEventKind, date: NaiveDate) -> i64 {
    let mut target = event.festival_date(date.year());
    if date > target {
        target = event.festival_date(date.year() + 1);
    }
    (target - date).num_days()
}

fn festival_event(date: NaiveDate) -> Option<SeasonalEventKind> {
    if date.month() == 12 && date.day() == 25 {
        Some(SeasonalEventKind::Christmas)
    } else if date.month() == 1 && date.day() == 1 {
        Some(SeasonalEventKind::NewYear)
    } else {
        None
    }
}

fn is_christmas_season(date: NaiveDate) -> bool {
    (date.month() == 11 && date.day() >= 25) || (date.month() == 12 && date.day() <= 26)
}
