package com.wintercogs.beyonddimensions.api.menu.interaction;

import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedStackTypedSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Read-only context for a slot click, created by the server after receiving it.
 * The clicked resource comes from server storage; {@link #sent()} contains client data used only for verification.
 */
public final class SlotClick
{
    // The menu defines constants only for left and right buttons; the middle button uses the vanilla slotClicked number
    private static final int MIDDLE_BUTTON = 2;

    /**
     * Slot kinds: storage grid (access by resource key), ordered resource slot (access by slot), flag slot and vanilla slot
     */
    public enum Kind
    {
        STORAGE, ORDERED, FLAG, VANILLA
    }

    /**
     * Shift modifier, for quick transfer
     */
    public static final int SHIFT = 1;
    /**
     * Ctrl, or Command on macOS
     */
    public static final int CTRL = 1 << 1;
    public static final int ALT = 1 << 2;
    public static final int SPACE = 1 << 3;
    /**
     * Second click of a double-click, determined as in the vanilla container screen
     */
    public static final int DOUBLE = 1 << 4;
    /**
     * Drop key action (Q by default), not a mouse button; holding {@link #CTRL} drops the whole stack
     */
    public static final int DROP = 1 << 5;
    /**
     * Button value used for non-mouse actions such as {@link #DROP}
     */
    public static final int NO_BUTTON = -1;
    /**
     * All modifier and click flags; the server rejects clicks with other bits set
     */
    public static final int MODIFIERS = SHIFT | CTRL | ALT | SPACE | DOUBLE | DROP;

    /**
     * Validate the button and modifier combination: drop has no mouse button and permits only {@link #DROP} and {@link #CTRL};
     * other clicks use the left, right or middle button (0..2).
     */
    public static boolean isValidInput(int button, int modifiers)
    {
        if ((modifiers & ~MODIFIERS) != 0)
            return false;
        if ((modifiers & DROP) != 0)
            return button == NO_BUTTON && (modifiers & ~(DROP | CTRL)) == 0;
        return button >= 0 && button <= 2;
    }

    private final BDBaseMenu menu;
    private final Player player;
    private final Slot slot;
    private final @Nullable AbstractStackTypedSlot typed;
    private final Kind kind;
    private final int button;
    private final int modifiers;
    private final long requested;
    private final KeyAmount sent;
    private final KeyAmount clicked;
    private final ItemStack carried;

    private SlotClick(BDBaseMenu menu, Player player, Slot slot, @Nullable AbstractStackTypedSlot typed, Kind kind,
                      int button, int modifiers, long requested, KeyAmount sent)
    {
        this.menu = menu;
        this.player = player;
        this.slot = slot;
        this.typed = typed;
        this.kind = kind;
        this.button = button;
        this.modifiers = modifiers;
        this.requested = requested;
        this.sent = sent;
        this.carried = menu.getCarried().copy();
        this.clicked = switch (kind)
        {
            case STORAGE ->
            {
                IStackKey<?> key = sent.key();
                yield key.isEmpty() ? empty() : new KeyAmount(key, typed.getStorage().getStackByKey(key).amount());
            }
            case ORDERED, FLAG -> typed.getStack();
            case VANILLA -> new KeyAmount(new ItemStackKey(slot.getItem()), slot.getItem().getCount());
        };
    }

    /**
     * @param modifiers held modifier keys, see {@link #SHIFT} and others
     * @param requested amount to extract ("extract x" in the context menu), or -1 if unspecified
     */
    public static SlotClick of(BDBaseMenu menu, Player player, Slot slot, KeyAmount sent, int button, int modifiers, long requested)
    {
        if (slot instanceof AbstractStackTypedSlot typed)
        {
            Kind kind = typed.isFake() ? Kind.FLAG : typed instanceof DisorderedStackTypedSlot ? Kind.STORAGE : Kind.ORDERED;
            return new SlotClick(menu, player, slot, typed, kind, button, modifiers, requested, sent);
        }
        return new SlotClick(menu, player, slot, null, Kind.VANILLA, button, modifiers, requested, sent);
    }

    private static KeyAmount empty()
    {
        return new KeyAmount(EmptyStackKey.INSTANCE, 0);
    }

    public BDBaseMenu menu()
    {
        return menu;
    }

    public Player player()
    {
        return player;
    }

    public Slot slot()
    {
        return slot;
    }

    public Kind kind()
    {
        return kind;
    }

    public boolean isResource()
    {
        return kind == Kind.STORAGE || kind == Kind.ORDERED;
    }

    public int button()
    {
        return button;
    }

    public boolean isLeft()
    {
        return button == AbstractContainerMenu.CONTAINER_CLICK_PRIMARY;
    }

    public boolean isRight()
    {
        return button == AbstractContainerMenu.CONTAINER_CLICK_SECONDARY;
    }

    public boolean isMiddle()
    {
        return button == MIDDLE_BUTTON;
    }

    /**
     * Bitwise combination of modifier keys held during the click and click flags
     */
    public int modifiers()
    {
        return modifiers;
    }

    /**
     * Whether Shift is held, for quick transfer
     */
    public boolean shift()
    {
        return (modifiers & SHIFT) != 0;
    }

    /**
     * Whether Ctrl is held (Command on macOS)
     */
    public boolean ctrl()
    {
        return (modifiers & CTRL) != 0;
    }

    public boolean alt()
    {
        return (modifiers & ALT) != 0;
    }

    public boolean space()
    {
        return (modifiers & SPACE) != 0;
    }

    /**
     * Whether this is the second click of a double-click, see {@link #DOUBLE}
     */
    public boolean doubleClick()
    {
        return (modifiers & DOUBLE) != 0;
    }

    /**
     * Whether this is a drop key action, see {@link #DROP}
     */
    public boolean drop()
    {
        return (modifiers & DROP) != 0;
    }

    /**
     * Requested extraction amount, or -1 if unspecified
     */
    public long requested()
    {
        return requested;
    }

    /**
     * Unverified resource and amount sent by the client
     */
    public KeyAmount sent()
    {
        return sent;
    }

    /**
     * Clicked resource and its actual server-side amount; empty means an empty slot was clicked
     */
    public KeyAmount clicked()
    {
        return clicked;
    }

    /**
     * Copy of the carried item at click time; changes do not affect the menu. Use {@link #setCarried} to change it.
     */
    public ItemStack carried()
    {
        return carried;
    }

    public void setCarried(ItemStack stack)
    {
        menu.setCarried(stack);
    }

    /**
     * Clicked BD slot (storage grid, ordered slot or flag slot); null for vanilla slots
     */
    public @Nullable AbstractStackTypedSlot typedSlot()
    {
        return typed;
    }

    /**
     * Storage containing the BD slot; null for vanilla slots
     */
    public @Nullable IStackHandler storage()
    {
        return typed == null ? null : typed.getStorage();
    }

    /**
     * Slot index in storage for an ordered slot, or -1 for other kinds
     */
    public int storageSlot()
    {
        return kind == Kind.ORDERED ? typed.getSlotIndex() : -1;
    }

    /**
     * Insert a resource and return the remainder. A storage grid inserts into the entire network; an ordered slot inserts into that slot only.
     */
    public KeyAmount insert(IStackKey<?> key, long amount, boolean simulate)
    {
        return switch (kind)
        {
            case STORAGE -> typed.getStorage().insert(key, amount, simulate);
            case ORDERED -> typed.getStorage().insert(typed.getSlotIndex(), key, amount, simulate);
            case FLAG, VANILLA -> new KeyAmount(key, amount);
        };
    }

    /**
     * Extract a resource and return the amount extracted. An ordered slot extracts only from that slot.
     */
    public KeyAmount extract(IStackKey<?> key, long amount, boolean simulate)
    {
        return switch (kind)
        {
            case STORAGE -> typed.getStorage().extract(key, amount, simulate, false);
            case ORDERED ->
            {
                KeyAmount inSlot = typed.getStack();
                yield inSlot.isEmpty() || !inSlot.key().isSameTypeSameComponents(key)
                        ? empty()
                        : typed.getStorage().extract(typed.getSlotIndex(), amount, simulate);
            }
            case FLAG, VANILLA -> empty();
        };
    }
}
