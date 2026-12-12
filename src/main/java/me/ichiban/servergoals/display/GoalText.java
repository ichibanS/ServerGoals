package me.ichiban.servergoals.display;

import me.ichiban.servergoals.config.Messages;
import me.ichiban.servergoals.goal.GoalDefinition;
import me.ichiban.servergoals.goal.RunningGoal;
import me.ichiban.servergoals.util.Durations;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

public final class GoalText {

    private GoalText() {
    }

    public static String number(long n) {
        return String.format(Locale.US, "%,d", n);
    }

    public static Component name(Messages messages, GoalDefinition goal) {
        return messages.parse(goal.name());
    }

    public static String plainName(Messages messages, GoalDefinition goal) {
        return PlainTextComponentSerializer.plainText().serialize(name(messages, goal));
    }

    public static String verb(Messages messages, GoalDefinition goal) {
        String verb = messages.string("verbs." + goal.type().getKey());
        return verb.isEmpty() ? goal.type().getKey().replace('_', ' ') : verb;
    }

    public static String timeLeft(RunningGoal goal, Instant now) {
        return Durations.format(Duration.between(now, goal.getEnds()));
    }

    public static Component bar(Messages messages, float progress) {
        int length = Math.max(5, Math.min(60, messages.integer("bar.length", 30)));
        int filled = Math.round(progress * length);
        if (filled == length && progress < 1f) filled = length - 1; // dont show it full before its actually done
        String full = messages.string("bar.filled");
        String empty = messages.string("bar.empty");
        return messages.parse(full.repeat(filled) + empty.repeat(length - filled));
    }

    public static TagResolver tags(Messages messages, RunningGoal goal, Instant now) {
        GoalDefinition def = goal.getDefinition();
        return TagResolver.resolver(Placeholder.component("goal", name(messages, def)),
                Placeholder.unparsed("progress", number(goal.getTotal())),
                Placeholder.unparsed("target", number(def.target())),
                Placeholder.unparsed("percent", String.valueOf(goal.getPercent())),
                Placeholder.unparsed("time_left", timeLeft(goal, now)),
                Placeholder.component("bar", bar(messages, goal.getProgress())),
                Placeholder.unparsed("verb", verb(messages, def)));
    }
}
