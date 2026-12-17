pub mod alerts;
pub mod backend;
pub mod commands;
pub mod config;
pub mod history;
pub mod manager;
pub mod schedule;
pub mod updater;

use alerts::AlertFormatter;
use commands::{BufferSender, CommandProcessor, MessageSender};
use config::PluginConfig;
use history::RestartHistory;
use manager::{RestartManager, SeasonalCelebrationKind, TickAction};
use pumpkin_plugin_api::command::{
    Arg, ArgumentType, Command, CommandError, CommandNode, ConsumedArgs,
};
use pumpkin_plugin_api::commands::CommandHandler;
use pumpkin_plugin_api::events::{EventHandler, EventRef, PlayerJoinEvent};
use pumpkin_plugin_api::scheduler;
use pumpkin_plugin_api::text::TextComponent;
use pumpkin_plugin_api::wit::pumpkin::plugin::event::EventPriority;
use pumpkin_plugin_api::wit::pumpkin::plugin::permission::PermissionLevel;
use pumpkin_plugin_api::wit::pumpkin::plugin::player::Player;
use pumpkin_plugin_api::wit::pumpkin::plugin::sounds::SoundCategory;
use pumpkin_plugin_api::{Context, Plugin, PluginMetadata, Server, register_plugin};
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::{Arc, RwLock};

static GLOBAL_PROCESSOR: RwLock<Option<Arc<CommandProcessor>>> = RwLock::new(None);
static GLOBAL_MANAGER: RwLock<Option<Arc<RestartManager>>> = RwLock::new(None);

fn get_processor() -> Result<Arc<CommandProcessor>, CommandError> {
    let lock = GLOBAL_PROCESSOR.read().unwrap();
    lock.as_ref().map(Arc::clone).ok_or_else(|| {
        CommandError::CommandFailed(TextComponent::text("RedstoneReboot engine not initialized"))
    })
}

fn get_manager() -> Option<Arc<RestartManager>> {
    let lock = GLOBAL_MANAGER.read().unwrap();
    lock.as_ref().map(Arc::clone)
}

struct PumpkinSender<'a> {
    sender: &'a pumpkin_plugin_api::command::CommandSender,
}

impl MessageSender for PumpkinSender<'_> {
    fn send(&mut self, message: &str) {
        let component = TextComponent::from_legacy_string(message);
        self.sender.send_message(component);
    }
}

struct RootCommandHandler;

impl CommandHandler for RootCommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        _args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_status(&mut wrapped);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct StatusSubcommandHandler;

impl CommandHandler for StatusSubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        _args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_status(&mut wrapped);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct NowSubcommandHandler;

impl CommandHandler for NowSubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let delay_val = match args.get_value("delay") {
                Arg::Num(Ok(num)) => match num {
                    pumpkin_plugin_api::wit::pumpkin::plugin::command::Number::Int32(v) => {
                        Some(v.max(0) as u32)
                    }
                    pumpkin_plugin_api::wit::pumpkin::plugin::command::Number::Int64(v) => {
                        Some(v.max(0) as u32)
                    }
                    _ => None,
                },
                _ => None,
            };

            let name = sender.get_name();
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_now(&mut wrapped, &name, delay_val);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct ScheduleSubcommandHandler;

impl CommandHandler for ScheduleSubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let delay_val = match args.get_value("seconds") {
                Arg::Num(Ok(num)) => match num {
                    pumpkin_plugin_api::wit::pumpkin::plugin::command::Number::Int32(v) => {
                        Some(v.max(0) as u32)
                    }
                    pumpkin_plugin_api::wit::pumpkin::plugin::command::Number::Int64(v) => {
                        Some(v.max(0) as u32)
                    }
                    _ => None,
                },
                _ => None,
            };

            let name = sender.get_name();
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_schedule(&mut wrapped, &name, delay_val);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct CancelSubcommandHandler;

impl CommandHandler for CancelSubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        _args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let name = sender.get_name();
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_cancel(&mut wrapped, &name);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct ReloadSubcommandHandler;

impl CommandHandler for ReloadSubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        _args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_reload(&mut wrapped);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct HistorySubcommandHandler;

impl CommandHandler for HistorySubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        _args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_history(&mut wrapped);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct HolidaySubcommandHandler;

impl CommandHandler for HolidaySubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        _args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_holiday(&mut wrapped);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct SeasonalJoinHandler;

impl EventHandler<PlayerJoinEvent> for SeasonalJoinHandler {
    async fn handle(&self, _server: Server, event: EventRef<'_, PlayerJoinEvent>) {
        let Ok(join) = event.get() else {
            return;
        };
        let manager = get_manager();
        if let Some(manager) = manager {
            let player = &join.player;
            let admin = is_pumpkin_admin(player).await;
            let player_id = player.get_name();
            if let Some(greeting) = manager.seasonal_greeting(&player_id, admin) {
                player.send_system_message(
                    TextComponent::from_legacy_string(&format!("[RedstoneReboot] {}", greeting)),
                    false,
                );
                let cfg = manager.config().read().unwrap().clone();
                if greeting.contains("Happy New Year!")
                    && cfg.seasonal.new_year.fireworks_for_admins
                {
                    play_firework_sounds(player);
                }
            }
        }
    }
}

async fn is_pumpkin_admin(player: &Player) -> bool {
    player.get_permission_level() == PermissionLevel::Four
        || player
            .has_permission("redstonereboot.admin".to_string())
            .await
}

fn print_update_changelog_if_needed(data_folder: &Path) {
    let marker_file = data_folder.join("last-seen-version.txt");
    let previous_version = fs::read_to_string(&marker_file)
        .ok()
        .map(|value| value.trim().to_string());
    let _ = fs::write(&marker_file, format!("{}\n", commands::VERSION));
    if previous_version.as_deref() == Some(commands::VERSION) {
        return;
    }

    for line in [
        "==========================================",
        &format!("New in RedstoneReboot v{}:", commands::VERSION),
        "- Seasonal events all year: Valentine's Day, April Fools' Day, Minecraft Anniversary, Summer Solstice, Halloween, Christmas, and New Year.",
        "- Christmas bell chime added to countdown alerts, plus a festival restart grace on December 25 and January 1.",
        "- New Year countdown, admin fireworks, and a year-in-review summary.",
        "- Pumpkin update checks query compatible releases directly from demonz.org.",
        "- /reboot holiday and /reboot checkupdate commands.",
        "Full details: https://demonz.org/projects/redstonereboot",
        "==========================================",
    ] {
        pumpkin_plugin_api::logging::log(pumpkin_plugin_api::logging::LogLevel::Info, line);
    }
}

fn play_firework_sounds(player: &Player) {
    player.play_custom_sound(
        "minecraft:entity.firework_rocket.launch",
        SoundCategory::Master,
        1.0,
        1.0,
    );
    player.play_custom_sound(
        "minecraft:entity.firework_rocket.blast",
        SoundCategory::Master,
        1.0,
        1.0,
    );
}

struct HelpSubcommandHandler;

impl CommandHandler for HelpSubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        _args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let lock = GLOBAL_PROCESSOR.read().unwrap();
        if let Some(processor) = lock.as_ref() {
            let mut wrapped = PumpkinSender { sender: &sender };
            processor.handle_help(&mut wrapped);
            Ok(0)
        } else {
            Err(CommandError::CommandFailed(TextComponent::text(
                "RedstoneReboot engine not initialized",
            )))
        }
    }
}

struct CheckUpdateSubcommandHandler;

impl CommandHandler for CheckUpdateSubcommandHandler {
    async fn handle(
        &self,
        sender: pumpkin_plugin_api::command::CommandSender,
        _server: Server,
        _args: ConsumedArgs,
    ) -> Result<i32, CommandError> {
        let processor = get_processor()?;
        let result = crate::updater::fetch_updates_async(commands::VERSION).await;
        let mut buffer = BufferSender::new();
        processor.handle_check_update_result(&mut buffer, &result);
        for message in buffer.messages {
            sender.send_message(TextComponent::from_legacy_string(&message));
        }
        Ok(0)
    }
}

pub struct RedstoneRebootPlugin;

impl Default for RedstoneRebootPlugin {
    fn default() -> Self {
        Self::new()
    }
}

impl Plugin for RedstoneRebootPlugin {
    fn new() -> Self {
        Self
    }

    fn metadata(&self) -> PluginMetadata {
        PluginMetadata {
            name: "RedstoneReboot".to_string(),
            version: commands::VERSION.to_string(),
            authors: vec!["Cyrusbye720".to_string()],
            description: "Automated restart and health monitoring engine for Pumpkin MC"
                .to_string(),
            dependencies: Vec::new(),
            permissions: vec![
                pumpkin_plugin_api::permissions::FS_READ_DATA.to_string(),
                pumpkin_plugin_api::permissions::FS_WRITE_DATA.to_string(),
                pumpkin_plugin_api::permissions::SYS_ENV.to_string(),
                pumpkin_plugin_api::permissions::HTTP_OUTBOUND.to_string(),
                pumpkin_plugin_api::permissions::NETWORK_DNS.to_string(),
            ],
        }
    }

    async fn on_load(&self, context: Context) -> pumpkin_plugin_api::Result<()> {
        let data_dir_str = context.get_data_folder();
        let data_folder = PathBuf::from(&data_dir_str);
        let _ = fs::create_dir_all(&data_folder);

        let config_path = data_folder.join("config.yml");
        let config = PluginConfig::load_and_migrate(&config_path).unwrap_or_default();

        let history_path = config.resolve_history_path(&data_folder);
        let history = RestartHistory::new_with_data_folder(history_path, Some(&data_folder));
        let backend = backend::BackendManager::new(&config.backend, data_folder.clone());
        let backend_summary = backend.summary();
        pumpkin_plugin_api::logging::log(
            pumpkin_plugin_api::logging::LogLevel::Info,
            &format!("RedstoneReboot active backend: {}", backend_summary),
        );
        if backend.effective_type() == backend::BackendType::LocalScript
            && backend.state() != backend::BackendState::Full
        {
            pumpkin_plugin_api::logging::log(
                pumpkin_plugin_api::logging::LogLevel::Info,
                &format!(
                    "Restart wrapper scripts ready at: {}/run.bat and {}/run.sh",
                    data_dir_str, data_dir_str
                ),
            );
        }

        if config.advanced.check_updates {
            scheduler::schedule_delayed_task(20, move |_| async move {
                updater::check_and_log_async(commands::VERSION).await;
            });
            scheduler::schedule_repeating_task(6 * 3600 * 20, 6 * 3600 * 20, move |_| async move {
                updater::check_and_log_async(commands::VERSION).await;
            });
        }

        let announce_discord = config.advanced.announce_discord;
        let manager = Arc::new(RestartManager::new(config, history, backend));
        let processor = Arc::new(CommandProcessor::new(
            Arc::clone(&manager),
            Some(config_path),
        ));

        {
            let mut mgr_lock = GLOBAL_MANAGER.write().unwrap();
            *mgr_lock = Some(Arc::clone(&manager));
            let mut proc_lock = GLOBAL_PROCESSOR.write().unwrap();
            *proc_lock = Some(Arc::clone(&processor));
        }

        let _ = context.register_event_handler::<PlayerJoinEvent, _>(
            SeasonalJoinHandler,
            EventPriority::Normal,
            false,
        );

        let command_names = ["reboot".to_string()];
        let status_node = CommandNode::literal("status").execute(StatusSubcommandHandler);

        let delay_arg = CommandNode::argument("delay", &ArgumentType::Integer((Some(0), None)))
            .execute(NowSubcommandHandler);
        let now_node = CommandNode::literal("now")
            .execute(NowSubcommandHandler)
            .then(delay_arg);

        let schedule_arg =
            CommandNode::argument("seconds", &ArgumentType::Integer((Some(0), None)))
                .execute(ScheduleSubcommandHandler);
        let schedule_node = CommandNode::literal("schedule").then(schedule_arg);

        let cancel_node = CommandNode::literal("cancel").execute(CancelSubcommandHandler);
        let reload_node = CommandNode::literal("reload").execute(ReloadSubcommandHandler);
        let history_node = CommandNode::literal("history").execute(HistorySubcommandHandler);
        let holiday_node = CommandNode::literal("holiday").execute(HolidaySubcommandHandler);
        let checkupdate_node =
            CommandNode::literal("checkupdate").execute(CheckUpdateSubcommandHandler);
        let update_node = CommandNode::literal("update").execute(CheckUpdateSubcommandHandler);
        let help_node = CommandNode::literal("help").execute(HelpSubcommandHandler);

        let command = Command::new(
            &command_names,
            "RedstoneReboot restart and server monitoring engine",
        )
        .execute(RootCommandHandler)
        .then(status_node)
        .then(now_node)
        .then(schedule_node)
        .then(cancel_node)
        .then(reload_node)
        .then(history_node)
        .then(holiday_node)
        .then(checkupdate_node)
        .then(update_node)
        .then(help_node);

        context
            .register_command(command, "redstonereboot.use".to_string())
            .await;

        let manager_for_task = Arc::clone(&manager);
        scheduler::schedule_repeating_task(20, 20, move |server| {
            let manager_for_task = Arc::clone(&manager_for_task);
            async move {
                let action = manager_for_task.tick();
                match action {
                    TickAction::None => {}
                    TickAction::WarningAlert {
                        seconds_remaining,
                        reason,
                        ..
                    } => {
                        let cfg = manager_for_task.config().read().unwrap().clone();
                        let time_str = AlertFormatter::format_duration(seconds_remaining as u64);

                        if cfg.alerts.chat.enabled {
                            let chat_msg = AlertFormatter::format_template(
                                &cfg.alerts.chat.format,
                                &time_str,
                                reason.display_name(),
                                &cfg.general.plugin_prefix,
                            );
                            server
                                .broadcast_message(
                                    TextComponent::from_legacy_string(&chat_msg),
                                    TextComponent::text("RedstoneReboot"),
                                )
                                .await;
                        }

                        let christmas_bell = manager_for_task.is_christmas_bell_active();
                        if cfg.alerts.title.enabled
                            || cfg.alerts.actionbar.enabled
                            || cfg.alerts.sound.enabled
                            || christmas_bell
                        {
                            let players = server.get_all_players();
                            for player in players {
                                if cfg.alerts.title.enabled {
                                    let main_title = AlertFormatter::format_template(
                                        &cfg.alerts.title.main_title,
                                        &time_str,
                                        reason.display_name(),
                                        &cfg.general.plugin_prefix,
                                    );
                                    let sub_title = AlertFormatter::format_template(
                                        &cfg.alerts.title.sub_title,
                                        &time_str,
                                        reason.display_name(),
                                        &cfg.general.plugin_prefix,
                                    );
                                    player
                                        .show_title(TextComponent::from_legacy_string(&main_title));
                                    player.show_subtitle(TextComponent::from_legacy_string(
                                        &sub_title,
                                    ));
                                }

                                if cfg.alerts.actionbar.enabled {
                                    let action_bar = AlertFormatter::format_template(
                                        &cfg.alerts.actionbar.format,
                                        &time_str,
                                        reason.display_name(),
                                        &cfg.general.plugin_prefix,
                                    );
                                    player.show_actionbar(TextComponent::from_legacy_string(
                                        &action_bar,
                                    ));
                                }

                                if cfg.alerts.sound.enabled {
                                    let raw_sound = cfg
                                        .alerts
                                        .sound
                                        .sound_name
                                        .to_ascii_lowercase()
                                        .replace('_', ".");
                                    let sound_id = if raw_sound.contains(':') {
                                        raw_sound
                                    } else {
                                        format!("minecraft:{}", raw_sound)
                                    };
                                    player.play_custom_sound(
                                        &sound_id,
                                        SoundCategory::Master,
                                        1.0,
                                        1.0,
                                    );
                                }

                                if christmas_bell {
                                    player.play_custom_sound(
                                        "minecraft:block.note_block.bell",
                                        SoundCategory::Master,
                                        1.0,
                                        1.0,
                                    );
                                }
                            }
                        }
                    }
                    TickAction::SeasonalConsole { message } => {
                        pumpkin_plugin_api::logging::log(
                            pumpkin_plugin_api::logging::LogLevel::Info,
                            &message,
                        );
                    }
                    TickAction::SeasonalCountdown { seconds_remaining } => {
                        for player in server.get_all_players() {
                            player.show_title(TextComponent::from_legacy_string(
                                "§a§lHappy New Year!",
                            ));
                            player.show_subtitle(TextComponent::from_legacy_string(&format!(
                                "§e{}",
                                seconds_remaining
                            )));
                            player.show_actionbar(TextComponent::from_legacy_string(&format!(
                                "§a§lHappy New Year in {}...",
                                seconds_remaining
                            )));
                        }
                    }
                    TickAction::SeasonalCelebration {
                        kind,
                        greeting,
                        command,
                        fireworks,
                        review,
                    } => {
                        pumpkin_plugin_api::logging::log(
                            pumpkin_plugin_api::logging::LogLevel::Info,
                            &greeting,
                        );
                        if let Some(review) = &review {
                            pumpkin_plugin_api::logging::log(
                                pumpkin_plugin_api::logging::LogLevel::Info,
                                review,
                            );
                        }
                        match kind {
                            SeasonalCelebrationKind::Christmas => {
                                for player in server.get_all_players() {
                                    if is_pumpkin_admin(&player).await {
                                        player.send_system_message(
                                            TextComponent::from_legacy_string(&format!(
                                                "[RedstoneReboot] {}",
                                                greeting
                                            )),
                                            false,
                                        );
                                        player.show_title(TextComponent::from_legacy_string(
                                            &greeting,
                                        ));
                                        player.show_actionbar(TextComponent::from_legacy_string(
                                            &greeting,
                                        ));
                                    }
                                }
                            }
                            SeasonalCelebrationKind::NewYear => {
                                server
                                    .broadcast_message(
                                        TextComponent::from_legacy_string(&format!(
                                            "§a§l{}",
                                            greeting
                                        )),
                                        TextComponent::text("RedstoneReboot"),
                                    )
                                    .await;
                                for player in server.get_all_players() {
                                    player.show_title(TextComponent::from_legacy_string(&format!(
                                        "§a§l{}",
                                        greeting
                                    )));
                                    player.show_subtitle(TextComponent::from_legacy_string(
                                        "§eA new year on the server",
                                    ));
                                    player.show_actionbar(TextComponent::from_legacy_string(
                                        &format!("§a§l{}", greeting),
                                    ));
                                    if fireworks && is_pumpkin_admin(&player).await {
                                        play_firework_sounds(&player);
                                    }
                                }
                            }
                        }
                        if let Some(command) = command {
                            server
                            .execute_command(
                                command.clone(),
                                pumpkin_plugin_api::wit::pumpkin::plugin::server::CommandSender::Console,
                            )
                            .await;
                        }
                    }
                    TickAction::FestivalPostponed {
                        event,
                        delay_minutes,
                        ..
                    } => {
                        let holiday = event.greeting();
                        let message = format!(
                            "§a§l{}§e The scheduled restart has been postponed by {} minutes.",
                            holiday, delay_minutes
                        );
                        server
                            .broadcast_message(
                                TextComponent::from_legacy_string(&message),
                                TextComponent::text("RedstoneReboot"),
                            )
                            .await;
                        for player in server.get_all_players() {
                            player.show_title(TextComponent::from_legacy_string(&format!(
                                "§a§l{}",
                                holiday
                            )));
                            player.show_subtitle(TextComponent::from_legacy_string(&format!(
                                "§eRestart postponed by {} minutes",
                                delay_minutes
                            )));
                            player.show_actionbar(TextComponent::from_legacy_string(&message));
                        }
                    }
                    TickAction::ExecuteShutdown { reason, .. } => {
                        let cfg = manager_for_task.config().read().unwrap().clone();
                        let final_msg = format!(
                            "{} §cServer is restarting NOW! Reason: §e{}",
                            cfg.general.plugin_prefix,
                            reason.display_name()
                        );
                        server
                            .broadcast_message(
                                TextComponent::from_legacy_string(&final_msg),
                                TextComponent::text("RedstoneReboot"),
                            )
                            .await;
                        let _ = server.save_all().await;
                        manager_for_task
                            .backend()
                            .read()
                            .unwrap()
                            .arm_restart_marker();

                        let shutdown_delay = cfg.advanced.shutdown_delay_ticks as u64;
                        if shutdown_delay > 0 {
                            scheduler::schedule_delayed_task(shutdown_delay, |s| async move {
                                s.execute_command(
                                "stop".to_string(),
                                pumpkin_plugin_api::wit::pumpkin::plugin::server::CommandSender::Console,
                            )
                            .await;
                            });
                        } else {
                            server
                            .execute_command(
                                "stop".to_string(),
                                pumpkin_plugin_api::wit::pumpkin::plugin::server::CommandSender::Console,
                            )
                            .await;
                        }
                    }
                }
            }
        });

        print_update_changelog_if_needed(&data_folder);
        pumpkin_plugin_api::logging::log(
            pumpkin_plugin_api::logging::LogLevel::Info,
            "==========================================",
        );
        pumpkin_plugin_api::logging::log(
            pumpkin_plugin_api::logging::LogLevel::Info,
            "§a§lRedstoneReboot is ready!",
        );
        if let Some(countdown_line) = manager.seasonal_countdown_line() {
            pumpkin_plugin_api::logging::log(
                pumpkin_plugin_api::logging::LogLevel::Info,
                &format!("§dSeasonal countdown: §f{}", countdown_line),
            );
        }
        if announce_discord {
            pumpkin_plugin_api::logging::log(
                pumpkin_plugin_api::logging::LogLevel::Info,
                "§e§lSupport RedstoneReboot §7- join our Discord: §e§nhttps://discord.gg/GYsTt96ypf",
            );
            pumpkin_plugin_api::logging::log(
                pumpkin_plugin_api::logging::LogLevel::Info,
                "§7Help, updates, sneak peeks, and friendly DemonZ support.",
            );
        }
        pumpkin_plugin_api::logging::log(
            pumpkin_plugin_api::logging::LogLevel::Info,
            "==========================================",
        );

        Ok(())
    }

    async fn on_unload(&self, _context: Context) -> pumpkin_plugin_api::Result<()> {
        if let Some(manager) = GLOBAL_MANAGER.write().unwrap().take() {
            manager.cancel_restart("Plugin Unload");
        }
        let _ = GLOBAL_PROCESSOR.write().unwrap().take();
        Ok(())
    }
}

register_plugin!(RedstoneRebootPlugin);
