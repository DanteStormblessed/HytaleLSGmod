package dev.hytalemodding.commands;

import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.permissions.HytalePermissions;
import dev.hytalemodding.LsgPlugin;
import dev.hytalemodding.api.LsgApiClient;
import dev.hytalemodding.api.LsgAppClient;

public class LsgCommandCollection extends AbstractCommandCollection {

    public LsgCommandCollection() {
        this(new LsgApiClient(), LsgPlugin.getAppClient());
    }

    public LsgCommandCollection(LsgApiClient apiClient, LsgAppClient appClient) {
        super("lsg", "Comandos principales del mod LifeSync-Games");
        requirePermission(HytalePermissions.fromCommand("Adventurer"));

        this.addSubCommand(new StatusCommand(apiClient, appClient));
        this.addSubCommand(new LoginCommand(apiClient));
        this.addSubCommand(new GuiCommand(apiClient));
        this.addSubCommand(new LogoutCommand());
        this.addSubCommand(new SyncCommand(appClient));
    }
}
