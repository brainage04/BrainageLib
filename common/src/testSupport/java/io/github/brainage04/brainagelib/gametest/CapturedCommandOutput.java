package io.github.brainage04.brainagelib.gametest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

public final class CapturedCommandOutput implements CommandSource {
    private final List<Component> messages = new ArrayList<>();

    public CommandSourceStack source(final MinecraftServer server) {
        return server.createCommandSourceStack().withSource(this);
    }

    @Override
    public synchronized void sendSystemMessage(final Component message) {
        this.messages.add(message);
    }

    @Override
    public boolean acceptsSuccess() {
        return true;
    }

    @Override
    public boolean acceptsFailure() {
        return true;
    }

    @Override
    public boolean shouldInformAdmins() {
        return false;
    }

    public synchronized List<Component> messages() {
        return List.copyOf(this.messages);
    }

    public synchronized List<String> messageTexts() {
        return this.messages.stream().map(Component::getString).toList();
    }

    public synchronized String text() {
        return String.join("\n", this.messageTexts());
    }

    public synchronized void clear() {
        this.messages.clear();
    }
}
