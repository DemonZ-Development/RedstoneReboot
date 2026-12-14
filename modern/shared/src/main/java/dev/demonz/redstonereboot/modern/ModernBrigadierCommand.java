package dev.demonz.redstonereboot.modern;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.demonz.redstonereboot.common.RedstoneRebootCore;
import dev.demonz.redstonereboot.common.command.BrigadierCommand;
import dev.demonz.redstonereboot.common.command.CommandProcessor;

import java.lang.reflect.Method;
import java.util.function.Consumer;

public final class ModernBrigadierCommand {

    private final CommandProcessor processor;

    public ModernBrigadierCommand(RedstoneRebootCore core) {
        this.processor = new CommandProcessor(core);
    }

    public <S> void register(CommandDispatcher<S> dispatcher, BrigadierCommand.CommandSourceFactory<S> factory) {
        LiteralArgumentBuilder<S> reboot = LiteralArgumentBuilder.literal("reboot");
        reboot.executes(ctx -> {
            processor.processStatus(factory.create(ctx.getSource()));
            return 1;
        });

        reboot.then(subcommand("status", factory, processor::processStatus,
            "redstonereboot.status", "redstonereboot.use"));
        reboot.then(subcommand("info", factory, processor::processInfo,
            "redstonereboot.status", "redstonereboot.use"));
        reboot.then(subcommand("doctor", factory, processor::processDoctor,
            "redstonereboot.doctor"));
        reboot.then(subcommand("history", factory, processor::processHistory,
            "redstonereboot.status", "redstonereboot.use"));
        reboot.then(subcommand("holiday", factory, processor::processHoliday,
            "redstonereboot.holiday", "redstonereboot.status", "redstonereboot.use"));
        reboot.then(subcommand("checkupdate", factory, processor::processCheckUpdate,
            "redstonereboot.checkupdate", "redstonereboot.status", "redstonereboot.use"));
        reboot.then(subcommand("dump", factory, processor::processDump,
            "redstonereboot.dump"));
        reboot.then(subcommand("cancel", factory, processor::processCancel,
            "redstonereboot.restart.cancel"));
        reboot.then(subcommand("reload", factory, processor::processReload,
            "redstonereboot.config.reload"));
        reboot.then(subcommand("help", factory, processor::processHelp));

        LiteralArgumentBuilder<S> now = LiteralArgumentBuilder.<S>literal("now")
            .executes(ctx -> execute(factory, ctx, sender -> processor.processNow(sender, 60),
                "redstonereboot.restart.now"));
        now.then(delayArgument("delay", 0, 3600, ctx -> execute(factory, ctx,
            sender -> processor.processNow(sender, ctx.getArgument("delay", Integer.class)),
            "redstonereboot.restart.now")));
        reboot.then(now);

        LiteralArgumentBuilder<S> schedule = LiteralArgumentBuilder.<S>literal("schedule");
        schedule.then(delayArgument("delay", 1, 86400, ctx -> execute(factory, ctx,
            sender -> processor.processSchedule(sender, ctx.getArgument("delay", Integer.class)),
            "redstonereboot.restart.schedule")));
        reboot.then(schedule);

        dispatcher.register(reboot);
    }

    private <S> LiteralArgumentBuilder<S> subcommand(
        String name,
        BrigadierCommand.CommandSourceFactory<S> factory,
        Consumer<CommandProcessor.CommandSender> action,
        String... permissions
    ) {
        return LiteralArgumentBuilder.<S>literal(name)
            .executes(ctx -> execute(factory, ctx, action, permissions));
    }

    private <S> int execute(
        BrigadierCommand.CommandSourceFactory<S> factory,
        CommandContext<S> ctx,
        Consumer<CommandProcessor.CommandSender> action,
        String... permissions
    ) {
        CommandProcessor.CommandSender sender = factory.create(ctx.getSource());
        if (!isAllowed(sender, permissions)) {
            sender.sendMessage("\u00A7cNo permission.");
            return 0;
        }
        action.accept(sender);
        return 1;
    }

    private boolean isAllowed(CommandProcessor.CommandSender sender, String... permissions) {
        if (permissions == null || permissions.length == 0) {
            return true;
        }
        for (String permission : permissions) {
            if (sender.hasPermission(permission)) {
                return true;
            }
        }
        return false;
    }

    private <S> RequiredArgumentBuilder<S, Integer> delayArgument(
        String name,
        int min,
        int max,
        Command<S> command
    ) {
        @SuppressWarnings("unchecked")
        ArgumentType<Integer> type = (ArgumentType<Integer>) integerArgument(min, max);
        return RequiredArgumentBuilder.<S, Integer>argument(name, type).executes(command);
    }

    private ArgumentType<?> integerArgument(int min, int max) {
        try {
            Class<?> argumentClass = Class.forName("net.minecraft.commands.arguments.IntegerArgument");
            Method method = argumentClass.getMethod("integer", int.class, int.class);
            Object value = method.invoke(null, min, max);
            if (value instanceof ArgumentType<?> argumentType) {
                return argumentType;
            }
        } catch ( ReflectiveOperationException | LinkageError ignored) {
        }
        return IntegerArgumentType.integer(min, max);
    }
}
