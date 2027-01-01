package com.cleanroommc.modularui.api;

import com.cleanroommc.modularui.factory.EntityGuiData;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.factory.GuiManager;
import com.cleanroommc.modularui.factory.ItemStackGuiData;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.GuiContainerWrapper;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.PacketBuffer;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * An interface for UI factories. They are responsible for opening synced GUIs and syncing necessary data.
 *
 * @param <D> gui data type
 */
@ApiStatus.AvailableSince("2.4.0")
public interface UIFactory<D extends GuiData> {

    /**
     * The name of this factory. Must be constant.
     *
     * @return the factory name
     */
    @NotNull
    String getFactoryName();

    /**
     * Creates the main panel for the GUI. Is called on client and server side.
     *
     * @param guiData     gui data
     * @param syncManager sync manager
     * @param settings    ui settings
     * @return new main panel
     */
    @ApiStatus.OverrideOnly
    @Nullable ModularPanel createPanel(D guiData, PanelSyncManager syncManager, UISettings settings);

    /**
     * Creates the screen for the GUI. Is only called on client side.
     *
     * @param guiData   gui data
     * @param mainPanel main panel created in {@link #createPanel(GuiData, PanelSyncManager, UISettings)}
     * @return new main panel
     */
    @SideOnly(Side.CLIENT)
    @ApiStatus.OverrideOnly
    @Nullable ModularScreen createScreen(D guiData, ModularPanel mainPanel);

    /**
     * Creates the screen wrapper for the GUI. Is only called on client side.
     *
     * @param container container for the gui
     * @param screen    the screen which was created in {@link #createScreen(GuiData, ModularPanel)}
     * @return new screen wrapper
     * @throws IllegalStateException if the wrapping screen is not a {@link net.minecraft.client.gui.inventory.GuiContainer GuiContainer} or if the
     *                               container inside is not the same as the one passed to this method. This method is not the thrower, but the
     *                               caller of this method.
     */
    @SideOnly(Side.CLIENT)
    @ApiStatus.OverrideOnly
    default IMuiScreen createScreenWrapper(ModularContainer container, ModularScreen screen) {
        return new GuiContainerWrapper(container, screen);
    }

    /**
     * The default container supplier. This is called when no custom container in {@link UISettings} is set.
     *
     * @return new container instance
     */
    default ModularContainer createContainer() {
        return new ModularContainer();
    }

    /**
     * A default function to check if the current interacting player can interact with the ui. If not overridden on {@link UISettings},
     * then this is called every tick while a UI opened by this factory is open. Once this function returns false, the UI is immediately
     * closed.
     *
     * @param player  current interacting player
     * @param guiData gui data of the current ui
     * @return if the player can interact with the player.
     */
    default boolean canInteractWith(EntityPlayer player, D guiData) {
        return player == guiData.getPlayer();
    }

    /**
     * Checks if a client may open this ui with {@link GuiManager#openFromClient(UIFactory, GuiData)}. Is called on the server, before the ui is
     * built. By default, uis bound to a position, an entity or an item stack can only be opened by the server. If you override this for one of
     * those, check everything the server checks before it opens the ui, for example when the block is right-clicked.
     *
     * @param player  player who wants to open the ui
     * @param guiData gui data the client sent
     * @return if the ui should be opened
     */
    default boolean canOpenFromClient(EntityPlayer player, D guiData) {
        if (guiData instanceof PosGuiData || guiData instanceof EntityGuiData || guiData instanceof ItemStackGuiData) return false;
        return canInteractWith(player, guiData);
    }

    /**
     * Writes the gui data to a buffer.
     *
     * @param guiData gui data
     * @param buffer  buffer
     */
    @ApiStatus.OverrideOnly
    void writeGuiData(D guiData, PacketBuffer buffer);

    /**
     * Reads and creates the gui data from the buffer.
     *
     * @param player player
     * @param buffer buffer
     * @return new gui data
     */
    @NotNull
    @ApiStatus.OverrideOnly
    D readGuiData(EntityPlayer player, PacketBuffer buffer);
}
