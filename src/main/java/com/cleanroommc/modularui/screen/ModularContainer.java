package com.cleanroommc.modularui.screen;

import com.cleanroommc.modularui.ModularUI;
import com.cleanroommc.modularui.api.inventory.ClickType;
import com.cleanroommc.modularui.core.mixins.early.minecraft.ContainerAccessor;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.network.NetworkUtils;
import com.cleanroommc.modularui.utils.Platform;
import com.cleanroommc.modularui.utils.item.ItemHandlerHelper;
import com.cleanroommc.modularui.utils.item.SlotItemHandler;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.PlayerSlotGroup;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.MustBeInvokedByOverriders;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

// TODO: any changes from 1.12?
public class ModularContainer extends Container {

    public static ModularContainer getCurrent(EntityPlayer player) {
        if (player.openContainer instanceof ModularContainer container) {
            return container;
        }
        return null;
    }

    private static final int DROP_TO_WORLD = -999;
    private static final int LEFT_MOUSE = 0;
    private static final int RIGHT_MOUSE = 1;

    private EntityPlayer player;
    private ModularSyncManager syncManager;
    private boolean init = true;
    private boolean constructed = false;
    // all phantom slots (inventory don't contain phantom slots)
    private final List<ModularSlot> phantomSlots = new ArrayList<>();
    private final List<ModularSlot> shiftClickSlots = new ArrayList<>();
    private GuiData guiData;
    // the tile this was opened for, null if it's not bound to one
    private TileEntity tile;
    private UISettings settings;

    @SideOnly(Side.CLIENT)
    private ModularScreen optionalScreen;

    public ModularContainer() {}

    @ApiStatus.Internal
    public void construct(EntityPlayer player, ModularSyncManager msm, UISettings settings, String mainPanelName, GuiData guiData) {
        this.player = player;
        this.syncManager = msm;
        this.syncManager.construct(this, mainPanelName);
        this.settings = settings;
        this.guiData = guiData;
        this.tile = getCurrentTile();
        sortShiftClickSlots();
        this.constructed = true;
    }

    @SideOnly(Side.CLIENT)
    void initializeClient(ModularScreen screen) {
        this.optionalScreen = screen;
    }

    @ApiStatus.Internal
    @SideOnly(Side.CLIENT)
    public void constructClientOnly() {
        this.player = Platform.getClientPlayer();
        this.syncManager = null;
    }

    public boolean isInitialized() {
        return this.player != null;
    }

    @SideOnly(Side.CLIENT)
    public ModularScreen getScreen() {
        if (this.optionalScreen == null) throw new NullPointerException("ModularScreen is not yet initialised!");
        return optionalScreen;
    }

    public ContainerAccessor acc() {
        return (ContainerAccessor) this;
    }

    public void onModularContainerOpened() {}

    /**
     * Called when this container closes. This is different to {@link Container#onContainerClosed(EntityPlayer)}, since that one is also
     * called from {@link GuiContainer#onGuiClosed()}, which means it is called even when the container may still exist.
     * This happens when a temporary client screen takes over (like JEI,NEI,etc.). This is only called when the container actually closes.
     */
    public void onModularContainerClosed() {}

    public void onModularContainerDisposed() {}

    @MustBeInvokedByOverriders
    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (this.syncManager != null) {
            this.syncManager.detectAndSendChanges(this.init);
        }
        this.init = false;
    }

    @MustBeInvokedByOverriders
    public void onUpdate() {
        // detectAndSendChanges is potentially called multiple times per tick, while this method is called exactly once per tick
        if (this.syncManager != null) {
            this.syncManager.onUpdate();
        }
    }

    private void sortShiftClickSlots() {
        this.shiftClickSlots.sort(Comparator.comparingInt(slot -> Objects.requireNonNull(slot.getSlotGroup()).getShiftClickPriority()));
    }

    @Override
    public void putStacksInSlots(ItemStack[] items) {
        if (this.inventorySlots.size() != items.length) {
            ModularUI.LOGGER.error("Here are {} slots, but expected {}", this.inventorySlots.size(), items.length);
        }
        for (int i = 0; i < Math.min(this.inventorySlots.size(), items.length); ++i) {
            this.getSlot(i).putStack(items[i]);
        }
    }

    @ApiStatus.Internal
    public void registerSlot(String panelName, ModularSlot slot) {
        if (slot.isPhantom()) {
            if (this.phantomSlots.contains(slot)) {
                throw new IllegalArgumentException("Tried to register slot which already exists!");
            }
            this.phantomSlots.add(slot);
        } else {
            if (this.inventorySlots.contains(slot)) {
                throw new IllegalArgumentException("Tried to register slot which already exists!");
            }
            addSlotToContainer(slot);
        }
        if (slot.getSlotGroupName() != null) {
            SlotGroup slotGroup = getSyncManager().getSlotGroup(panelName, slot.getSlotGroupName());
            if (slotGroup == null) {
                ModularUI.LOGGER.throwing(new IllegalArgumentException("SlotGroup '" + slot.getSlotGroupName() + "' is not registered!"));
                return;
            }
            slot.slotGroup(slotGroup);
        }
        if (slot.getSlotGroup() != null) {
            SlotGroup slotGroup = slot.getSlotGroup();
            if (slotGroup.allowShiftTransfer()) {
                this.shiftClickSlots.add(slot);
                if (this.constructed) {
                    sortShiftClickSlots();
                }
            }
        }
    }

    @Contract("_, null, null -> fail")
    @NotNull
    @ApiStatus.Internal
    public SlotGroup validateSlotGroup(String panelName, @Nullable String slotGroupName, @Nullable SlotGroup slotGroup) {
        if (slotGroup != null) {
            if (getSyncManager().getSlotGroup(panelName, slotGroup.getName()) == null) {
                throw new IllegalArgumentException("Slot group is not registered in the GUI.");
            }
            return slotGroup;
        }
        if (slotGroupName != null) {
            slotGroup = getSyncManager().getSlotGroup(panelName, slotGroupName);
            if (slotGroup == null) {
                throw new IllegalArgumentException("Can't find slot group for name " + slotGroupName);
            }
            return slotGroup;
        }
        throw new IllegalArgumentException("Either the slot group or the name must not be null!");
    }

    public ModularSyncManager getSyncManager() {
        if (this.syncManager == null) {
            throw new IllegalStateException("GuiSyncManager is not available for client only GUI's.");
        }
        return this.syncManager;
    }

    public boolean isClient() {
        return this.syncManager == null || NetworkUtils.isClient(this.player);
    }

    public boolean isClientOnly() {
        return this.syncManager == null;
    }

    public EntityPlayer getPlayer() {
        return player;
    }

    public GuiData getGuiData() {
        return guiData;
    }

    public ModularSlot getModularSlot(int index) {
        Slot slot = this.inventorySlots.get(index);
        if (slot instanceof ModularSlot modularSlot) {
            return modularSlot;
        }
        throw new IllegalStateException("A non-ModularSlot was found, but all slots in a ModularContainer must extend ModularSlot.");
    }

    public List<ModularSlot> getShiftClickSlots() {
        return Collections.unmodifiableList(this.shiftClickSlots);
    }

    public void onSlotChanged(ModularSlot slot, ItemStack stack, boolean onlyAmountChanged) {}

    @Override
    public boolean canDragIntoSlot(@NotNull Slot slotIn) {
        return !(slotIn instanceof ModularSlot slot) || slot.canDragIntoSlot();
    }

    private @Nullable TileEntity getCurrentTile() {
        return this.guiData instanceof PosGuiData posGuiData ? posGuiData.getTileEntity() : null;
    }

    /**
     * @return false if the tile this was opened for was removed or replaced
     */
    public boolean isTileThere() {
        return this.tile == getCurrentTile();
    }

    @Override
    public boolean canInteractWith(@NotNull EntityPlayer playerIn) {
        // the tile can be removed or replaced while this is open
        return isTileThere() && this.settings.canPlayerInteractWithUI(playerIn);
    }

    @Override
    public ItemStack slotClick(int slotId, int mouseButton, int mode, EntityPlayer player) {
        if (player instanceof EntityPlayerMP playerMP && !isTileThere()) {
            // the tile can be gone before the next player tick closes this, show the client what it really has
            playerMP.sendContainerToPlayer(this);
            return null;
        }
        ClickType clickTypeIn = ClickType.fromNumber(mode);
        ItemStack returnable = null;
        InventoryPlayer inventoryplayer = player.inventory;

        if (clickTypeIn == ClickType.QUICK_CRAFT || acc().getDragEvent() != 0) {
            return super.slotClick(slotId, mouseButton, mode, player);
        }

        if ((clickTypeIn == ClickType.PICKUP || clickTypeIn == ClickType.QUICK_MOVE) &&
                (mouseButton == LEFT_MOUSE || mouseButton == RIGHT_MOUSE)) {
            if (slotId == DROP_TO_WORLD) {
                // vanilla only clears the cursor when the stack size hits exactly 0, an invalid stack would drop forever
                if (Platform.isStackEmpty(inventoryplayer.getItemStack())) {
                    inventoryplayer.setItemStack(null);
                    return Platform.EMPTY_STACK;
                }
                return superSlotClick(slotId, mouseButton, mode, player);
            }

            // early return
            if (slotId < 0) return Platform.EMPTY_STACK;

            if (clickTypeIn == ClickType.QUICK_MOVE) {
                Slot fromSlot = getSlot(slotId);

                if (!fromSlot.canTakeStack(player)) {
                    return Platform.EMPTY_STACK;
                }

                if (NEAAnimationHandler.shouldHandleNEA(this)) {
                    returnable = NEAAnimationHandler.injectQuickMove(this, player, slotId, fromSlot);
                } else {
                    returnable = handleQuickMove(player, slotId, fromSlot);
                }
            } else {
                Slot clickedSlot = getSlot(slotId);

                if (clickedSlot != null) {
                    ItemStack slotStack = clickedSlot.getStack();
                    ItemStack heldStack = inventoryplayer.getItemStack();

                    // treat invalid stacks (stack size <= 0) as empty so they can't be picked up and duped
                    if (Platform.isStackEmpty(slotStack)) slotStack = null;
                    if (Platform.isStackEmpty(heldStack)) {
                        heldStack = null;
                        inventoryplayer.setItemStack(null);
                    }

                    // if (slotStack != null) {
                    //     returnable = slotStack.copy();
                    // } // Removed

                    if (slotStack == null) {
                        if (heldStack != null && clickedSlot.isItemValid(heldStack)) {
                            int stackCount = mouseButton == LEFT_MOUSE ? heldStack.stackSize : 1;

                            int lim = stackLimit(clickedSlot, heldStack);
                            if (stackCount > lim) {
                                stackCount = lim;
                            }

                            clickedSlot.putStack(heldStack.splitStack(stackCount));

                            if (heldStack.stackSize == 0) {
                                inventoryplayer.setItemStack(null);
                            }
                        }
                    } else if (clickedSlot.canTakeStack(player)) {
                        if (heldStack == null) {
                            // int toRemove = mouseButton == LEFT_MOUSE ? slotStack.stackSize : (slotStack.stackSize + 1) / 2; // Removed
                            int s = Math.min(slotStack.stackSize, slotStack.getMaxStackSize());
                            int toRemove = mouseButton == LEFT_MOUSE ? s : (s + 1) / 2; // Added
                            // inventoryplayer.setItemStack(clickedSlot.decrStackSize(toRemove)); // Removed
                            inventoryplayer.setItemStack(slotStack.splitStack(toRemove)); // Added

                            if (slotStack.stackSize == 0) {
                                // clickedSlot.putStack(null); // Removed
                                slotStack = null; // Added
                            }
                            clickedSlot.putStack(slotStack); // Added

                            clickedSlot.onPickupFromSlot(player, inventoryplayer.getItemStack());
                        } else if (clickedSlot.isItemValid(heldStack)) {
                            if (slotStack.getItem() == heldStack.getItem() &&
                                    slotStack.getItemDamage() == heldStack.getItemDamage() &&
                                    ItemStack.areItemStackTagsEqual(slotStack, heldStack)) {
                                int stackCount = mouseButton == 0 ? heldStack.stackSize : 1;

                                int lim = stackLimit(clickedSlot, heldStack);
                                if (stackCount > lim - slotStack.stackSize) {
                                    stackCount = lim - slotStack.stackSize;
                                }

                                heldStack.splitStack(stackCount);

                                if (heldStack.stackSize == 0) {
                                    inventoryplayer.setItemStack(null);
                                }

                                slotStack.stackSize += stackCount;
                                clickedSlot.putStack(slotStack); // Added
                            } else if (heldStack.stackSize <= stackLimit(clickedSlot, heldStack)) {
                                clickedSlot.putStack(heldStack);
                                inventoryplayer.setItemStack(slotStack);
                            }
                        } else if (slotStack.getItem() == heldStack.getItem() &&
                                heldStack.getMaxStackSize() > 1 &&
                                (!slotStack.getHasSubtypes() || slotStack.getItemDamage() == heldStack.getItemDamage()) &&
                                ItemStack.areItemStackTagsEqual(slotStack, heldStack)) {
                            int stackCount = slotStack.stackSize;

                            if (stackCount > 0 && stackCount + heldStack.stackSize <= heldStack.getMaxStackSize()) {
                                heldStack.stackSize += stackCount;
                                slotStack = clickedSlot.decrStackSize(stackCount);

                                if (slotStack.stackSize == 0) {
                                    clickedSlot.putStack(null);
                                }

                                clickedSlot.onPickupFromSlot(player, inventoryplayer.getItemStack());
                            }
                        }
                    }

                    clickedSlot.onSlotChanged();
                }
            }
            detectAndSendChanges();
            return returnable;
        } else if (clickTypeIn == ClickType.SWAP && mouseButton >= 0 && mouseButton < 9) {
            // minecraft does not check if the hotbar slot can actually take and put items
            Slot hotbarSlot = findPlayerSlot(player, mouseButton); // mouseButton is the slot index here
            if (hotbarSlot != null) {
                Slot fromSlot = getSlot(slotId);
                ItemStack fromItem = fromSlot.getStack();
                ItemStack hotbarStack = hotbarSlot.getStack();
                if (hotbarSlot == fromSlot) return null;
                // vanilla would copy an invalid stack (stack size <= 0) into the hotbar without clearing the slot
                if (fromItem != null && Platform.isStackEmpty(fromItem)) return null;
                if (fromItem != null && !hotbarSlot.isItemValid(fromItem)) return null;
                if (hotbarStack != null && !hotbarSlot.canTakeStack(player)) return null;
                // vanilla would put the whole hotbar stack into the empty slot and ignore its stack limit
                if (fromItem == null && hotbarStack != null && fromSlot.isItemValid(hotbarStack)) {
                    int limit = stackLimit(fromSlot, hotbarStack);
                    if (limit <= 0) return null;
                    if (hotbarStack.stackSize > limit) {
                        fromSlot.putStack(hotbarStack.splitStack(limit));
                        hotbarSlot.onSlotChanged();
                        return null;
                    }
                }
            }
        }

        return superSlotClick(slotId, mouseButton, mode, player);
    }

    // this method properly takes into account max item stack size and max slot limit
    public static int stackLimit(Slot slot, ItemStack stack) {
        if (stack == null) return 0;
        if (slot instanceof SlotItemHandler slotItemHandler) {
            // this is triggered for modular slots
            return slotItemHandler.getItemStackLimit(stack);
        }
        // anything else is just extra safety, but will likely never be triggered
        if (slot instanceof com.gtnewhorizons.modularui.api.forge.SlotItemHandler slotItemHandler) {
            return slotItemHandler.getItemStackLimit(stack);
        }
        return Math.min(slot.getSlotStackLimit(), stack.getMaxStackSize());
    }

    protected final @NotNull ItemStack superSlotClick(int slotId, int mouseButton, int mode, @NotNull EntityPlayer player) {
        return super.slotClick(slotId, mouseButton, mode, player);
    }

    protected Slot findPlayerSlot(EntityPlayer player, int index) {
        if (player == this.player || player.getEntityId() == this.player.getEntityId()) {
            // if we want a slot of the player who opened the ui, we can just use the slot group
            SlotGroup slotGroup = this.syncManager.getSlotGroup(PlayerSlotGroup.NAME);
            if (slotGroup == null) return findExternalPlayerSlot(player, index);
            for (Slot slot : slotGroup.getSlots()) {
                if (slot.getSlotIndex() == index) {
                    return slot;
                }
            }
        }
        return findExternalPlayerSlot(player, index);
    }

    protected Slot findExternalPlayerSlot(EntityPlayer player, int index) {
        // go through all slots and find a slot with a matching player and index
        for (Slot slot : this.inventorySlots) {
            EntityPlayer slotPlayer = ModularSlot.getPlayerSlotPlayer(slot);
            if (slotPlayer != null &&
                    (player == slotPlayer || player.getEntityId() == slotPlayer.getEntityId()) &&
                    slot.getSlotIndex() == index) {
                return slot;
            }
        }
        return null;
    }

    public final ItemStack handleQuickMove(EntityPlayer player, int slotId, Slot fromSlot) {
        // looping so that crafting works properly
        ItemStack returnable;
        ItemStack remainder;
        do {
            remainder = transferStackInSlot(player, slotId);
            returnable = Platform.copyStack(remainder);
        } while (!Platform.isStackEmpty(remainder) && ItemHandlerHelper.canItemStacksStack(fromSlot.getStack(), remainder));
        return returnable;
    }

    @Override
    public @Nullable ItemStack transferStackInSlot(@NotNull EntityPlayer playerIn, int index) {
        ModularSlot slot = getModularSlot(index);
        if (!slot.isPhantom()) {
            ItemStack stack = slot.getStack();
            if (!Platform.isStackEmpty(stack)) {
                ItemStack copy = stack.copy();
                stack = stack.copy();
                int base = 0;
                if (stack.stackSize > stack.getMaxStackSize()) {
                    base = stack.stackSize - stack.getMaxStackSize();
                    stack.stackSize = stack.getMaxStackSize();
                }
                ItemStack remainder = transferItem(slot, stack.copy());
                if (ItemStack.areItemStacksEqual(remainder, stack)) return Platform.EMPTY_STACK;
                if (base == 0 && (remainder == null || remainder.stackSize < 1)) stack = null;
                else stack.stackSize = base + remainder.stackSize;
                slot.putStack(stack);
                slot.onSlotChange(remainder, copy);
                slot.onPickupFromSlot(playerIn, remainder);
                slot.onCraftShiftClick(playerIn, remainder);
                return copy; // return a non-empty stack if insertion was successful, this causes this function to be called again, important for crafting
            }
        }
        return null;
    }

    protected ItemStack transferItem(ModularSlot fromSlot, ItemStack fromStack) {
        @Nullable SlotGroup fromSlotGroup = fromSlot.getSlotGroup();
        for (ModularSlot toSlot : getShiftClickSlots()) {
            SlotGroup slotGroup = Objects.requireNonNull(toSlot.getSlotGroup());
            // func_111238_b: isEnabled
            if (slotGroup != fromSlotGroup && toSlot.func_111238_b() && toSlot.isItemValid(fromStack)) {
                ItemStack toStack = toSlot.getStack();
                if (!fromSlot.isPhantom() && ItemHandlerHelper.canItemStacksStack(fromStack, toStack)) {
                    int j = toStack.stackSize + fromStack.stackSize;
                    int maxSize = toSlot.getItemStackLimit(fromStack);

                    if (j <= maxSize) {
                        fromStack.stackSize = 0;
                        toStack.stackSize = j;
                        toSlot.onSlotChanged();
                    } else if (toStack.stackSize < maxSize) {
                        fromStack.stackSize -= maxSize - toStack.stackSize;
                        toStack.stackSize = maxSize;
                        toSlot.onSlotChanged();
                    }

                    if (fromStack.stackSize < 1) {
                        return fromStack;
                    }
                }
            }
        }
        boolean hasNonEmptyPhantom = false;
        // now insert into first empty slot (phantom or not) and check if we have any non-empty phantom slots
        for (ModularSlot toSlot : getShiftClickSlots()) {
            ItemStack itemstack = toSlot.getStack();
            SlotGroup slotGroup = Objects.requireNonNull(toSlot.getSlotGroup());
            // func_111238_b: isEnabled
            if (slotGroup != fromSlotGroup && toSlot.func_111238_b() && toSlot.isItemValid(fromStack)) {
                if (toSlot.isPhantom()) {
                    if (!Platform.isStackEmpty(itemstack)) {
                        // skip non-empty phantom for now
                        hasNonEmptyPhantom = true;
                    } else {
                        toSlot.putStack(fromStack.copy());
                        return fromStack;
                    }
                } else if (Platform.isStackEmpty(itemstack)) {
                    if (fromStack.stackSize > toSlot.getItemStackLimit(fromStack)) {
                        toSlot.putStack(fromStack.splitStack(toSlot.getItemStackLimit(fromStack)));
                    } else {
                        toSlot.putStack(fromStack.splitStack(fromStack.stackSize));
                    }
                    if (fromStack.stackSize < 1) {
                        break;
                    }
                }
            }
        }
        if (!hasNonEmptyPhantom) return fromStack;

        // now insert into the first phantom slot we can find (will be non-empty)
        // unfortunately, when all phantom slots are used it will always overwrite the first one
        for (ModularSlot toSlot : getShiftClickSlots()) {
            SlotGroup slotGroup = Objects.requireNonNull(toSlot.getSlotGroup());
            // func_111238_b: isEnabled
            if (slotGroup != fromSlotGroup && toSlot.isPhantom() && toSlot.func_111238_b() && toSlot.isItemValid(fromStack)) {
                // don't check for stackable, just overwrite
                toSlot.putStack(fromStack.copy());
                return fromStack;
            }
        }
        return fromStack;
    }
}
