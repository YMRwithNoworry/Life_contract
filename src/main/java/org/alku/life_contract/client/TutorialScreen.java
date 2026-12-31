package org.alku.life_contract.client;

import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.alku.life_contract.KeyBindings;
import org.alku.life_contract.Life_contract;
import org.alku.life_contract.NetworkHandler;
import org.alku.life_contract.TutorialPayload;
import org.alku.life_contract.airdrop.Airdrop;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

@EventBusSubscriber(modid = Life_contract.MODID, value = Dist.CLIENT)
public final class TutorialScreen extends Screen {
    private static final int GOLD = 0xFFFFD474;
    private static final int MINT = 0xFF81EDC6;
    private static final int TEXT = 0xFFE3E9F1;
    private static final String PREFIX = "gui.life_contract.tutorial.";
    private static boolean pending;
    private static final List<String> USE_ITEM_LESSONS = List.of("wand", "egg", "bomb", "supply", "contract");

    private record Lesson(String id, ItemLike icon, KeyMapping key) {
        Lesson(String id, ItemLike icon) {
            this(id, icon, null);
        }
    }

    private final List<Lesson> lessons;
    private int index;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private Button target;
    private Button next;
    private boolean tried;
    private boolean insufficient;
    private List<FormattedCharSequence> instructions;
    private List<FormattedCharSequence> result;
    private ItemStack icon;
    private int previewWidth;
    private String searchTerm = "";
    private EditBox search;
    private int lineHeight;

    private TutorialScreen(Minecraft client) {
        super(text("title"));
        lessons = List.of(
                new Lesson("team", Life_contract.TEAM_ORGANIZER.get(), client.options.keyPlayerList),
                new Lesson("join", Items.PLAYER_HEAD, client.options.keyChat),
                new Lesson("storage", Items.CHEST, KeyBindings.OPEN_TEAM_INVENTORY),
                new Lesson("currency", Life_contract.SUBLIMATION.get()),
                new Lesson("hub", Items.EMERALD, KeyBindings.OPEN_MUTATION_TREE),
                new Lesson("search", Items.SPYGLASS),
                new Lesson("buy", Items.TORCH),
                new Lesson("gear", Life_contract.ACCESSORY_ITEMS.get("ruby_pendant").get()),
                new Lesson("skill", Items.NETHER_STAR, KeyBindings.USE_ACCESSORY_ACTIVE),
                new Lesson("upgrade", Items.IRON_SWORD, KeyBindings.OPEN_MUTATION_TREE),
                new Lesson("contract", Life_contract.SOUL_CONTRACT.get()),
                new Lesson("wand", Life_contract.FOLLOWER_WAND.get()),
                new Lesson("egg", Life_contract.CREATURE_EGG.get()),
                new Lesson("supply", Airdrop.DISPOSABLE_FLARE_GUN.get()),
                new Lesson("bomb", Life_contract.SPORE_BOMB.get()),
                new Lesson("lives", Items.TOTEM_OF_UNDYING),
                new Lesson("revive", Items.GOLDEN_APPLE),
                new Lesson("border", Items.COMPASS),
                new Lesson("events", Items.BEACON),
                new Lesson("end", Items.ENDER_EYE),
                new Lesson("commands", Items.WRITABLE_BOOK));
    }

    public static void requestOpen() {
        pending = true;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (!pending) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || !client.player.isAlive() || client.player.tickCount < 10
                || client.screen != null || client.getOverlay() != null
                || client.player.containerMenu != client.player.inventoryMenu) return;
        pending = false;
        client.setScreen(new TutorialScreen(client));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        pending = false;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(PREFIX + key, args);
    }

    private Component lessonText(String field) {
        Lesson lesson = lessons.get(index);
        KeyMapping key = lesson.key();
        Component binding = key == null ? Component.empty() : key.isUnbound()
                ? text("unbound") : key.getTranslatedKeyMessage();
        return text(lesson.id() + "." + field, binding);
    }

    @Override
    protected void init() {
        panelWidth = Math.min(390, width - 16);
        left = (width - panelWidth) / 2;
        int content = panelWidth - 36;
        instructions = font.split(lessonText("body"), content);
        result = font.split(insufficient ? text("buy.insufficient") : lessonText("result"), content);
        boolean hub = lessons.get(index).id().equals("hub");
        boolean filter = lessons.get(index).id().equals("search");
        int extra = hub ? 24 : 0;
        int resultLines = result.size();
        if (filter) {
            resultLines = Math.max(resultLines, font.split(text("search.empty"), content).size());
            resultLines = Math.max(resultLines, font.split(text("search.found"), content).size());
        }
        if (lessons.get(index).id().equals("buy")) {
            resultLines = Math.max(font.split(text("buy.insufficient"), content).size(),
                    font.split(lessonText("result"), content).size());
        }
        int lines = instructions.size() + resultLines;
        lineHeight = Math.clamp((height - 138 - extra) / Math.max(lines, 1), 9, 11);
        panelHeight = Math.min(height - 8, Math.max(196, 130 + extra + lines * lineHeight));
        top = (height - panelHeight) / 2;
        icon = new ItemStack(lessons.get(index).icon());

        int right = left + panelWidth - 12;
        int actionY = top + 56 + instructions.size() * lineHeight;
        previewWidth = filter ? 0 : Math.max(78, Math.max(font.width(lessonText("before")), font.width(lessonText("after"))) + 12);
        int actionX = left + 20 + previewWidth;
        // 商店演练复用真实界面的相对位置，输入和点击都只更新本地预览。
        search = null;
        if (filter) {
            actionX = right - 110;
            search = new EditBox(font, left + 13, actionY + 1, actionX - left - 21, 20,
                    Component.translatable("gui.life_contract.shop.search"));
            search.setMaxLength(48);
            search.setHint(Items.TORCH.getDescription());
            search.setValue(searchTerm);
            search.setResponder(value -> {
                searchTerm = value;
                updateSearch();
            });
            addRenderableWidget(search);
        }
        if (hub) {
            Button lower = Button.builder(Component.translatable("gui.life_contract.upgrade_hub.mutations"),
                    button -> {}).bounds(actionX, actionY + 24, right - actionX, 20).build();
            lower.active = false;
            addRenderableWidget(lower);
        }
        target = addRenderableWidget(Button.builder(lessonText("action"), button -> practice())
                .bounds(actionX, actionY, right - actionX, 22).build());
        int footer = top + panelHeight - 31;
        addRenderableWidget(Button.builder(text("skip"), button -> onClose())
                .bounds(left + 12, footer, 72, 20).build());
        Button previous = addRenderableWidget(Button.builder(text("previous"), button -> move(-1))
                .bounds(right - 151, footer, 70, 20).build());
        previous.active = index > 0;
        next = addRenderableWidget(Button.builder(text(index == lessons.size() - 1 ? "finish" : "next"),
                button -> move(1)).bounds(right - 77, footer, 77, 20).build());
        target.active = !tried || filter;
        if (tried) setFocused(next);
        if (search != null) updateSearch();
    }

    private void updateSearch() {
        String query = searchTerm.strip().toLowerCase(Locale.ROOT);
        boolean matches = query.isEmpty() || Items.TORCH.getDescription().getString()
                .toLowerCase(Locale.ROOT).contains(query) || "minecraft:torch".contains(query);
        target.setMessage(Component.translatable(tried ? "gui.life_contract.shop.affordable_on"
                : "gui.life_contract.shop.affordable"));
        Component feedback = matches ? lessonText("result") : text("search.empty");
        if (matches && tried) feedback = text("search.found");
        result = font.split(feedback, panelWidth - 36);
    }

    private void practice() {
        if (insufficient) {
            insufficient = false;
            result = font.split(lessonText("result"), panelWidth - 36);
        }
        tried = search == null || !tried;
        target.active = search != null;
        if (search != null) updateSearch();
        setFocused(tried ? next : target);
    }

    private void move(int direction) {
        if (index + direction < 0) return;
        if (index + direction == lessons.size()) {
            onClose();
            return;
        }
        searchTerm = "";
        index += direction;
        tried = false;
        insufficient = false;
        rebuildWidgets();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE || (search != null && search.isFocused())) {
            return super.keyPressed(key, scanCode, modifiers);
        }
        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_LEFT) {
            move(key == GLFW.GLFW_KEY_RIGHT ? 1 : -1);
            return true;
        }
        KeyMapping binding = lessons.get(index).key();
        if (!tried && binding != null && !binding.isUnbound() && binding.matches(key, scanCode)) {
            practice();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && target.active
                 && target.isMouseOver(mouseX, mouseY)) {
            String lesson = lessons.get(index).id();
            if (!lesson.equals("buy")) {
                if (USE_ITEM_LESSONS.contains(lesson)) {
                    practice();
                    return true;
                }
                return super.mouseClicked(mouseX, mouseY, button);
            }
            insufficient = true;
            result = font.split(text("buy.insufficient"), panelWidth - 36);
            setFocused(target);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        if (minecraft.getConnection() != null && minecraft.player != null) {
            NetworkHandler.sendToServer(TutorialPayload.INSTANCE);
            minecraft.player.displayClientMessage(text("replay"), false);
        }
        super.onClose();
    }

    @Override
    public Component getNarrationMessage() {
        return getTitle().copy().append(" ").append(lessonText("title")).append(" ")
                .append(lessonText("body")).append(" ").append(lessonText("result"));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int right = left + panelWidth;
        int bottom = top + panelHeight;
        graphics.fill(0, 0, width, height, 0x7504080E);
        graphics.fill(left, top, right, bottom, 0xFA101B27);
        graphics.renderOutline(left, top, panelWidth, panelHeight, 0xFF476175);
        graphics.fill(left + 1, top + 1, right - 1, top + 25, 0xFF1D3041);
        graphics.drawString(font, title, left + 12, top + 9, GOLD);
        String progress = (index + 1) + " / " + lessons.size();
        graphics.drawString(font, progress, right - 12 - font.width(progress), top + 9, TEXT);
        int line = left + 12;
        graphics.fill(line, top + 24, right - 12, top + 26, 0xFF34495C);
        graphics.fill(line, top + 24, line + (panelWidth - 24) * (index + 1) / lessons.size(), top + 26, GOLD);

        graphics.renderItem(icon, line, top + 30);
        graphics.drawString(font, lessonText("title"), line + 23, top + 34, 0xFFFFFFFF);
        drawLines(graphics, instructions, top + 51, TEXT);
        int actionY = target.getY();
        if (search == null) {
            graphics.fill(line, actionY, line + previewWidth, actionY + 22, 0xFF233A4C);
            graphics.drawCenteredString(font, lessonText(tried ? "after" : "before"),
                    line + previewWidth / 2, actionY + 7, tried ? MINT : TEXT);
        }
        int y = actionY + (lessons.get(index).id().equals("hub") ? 52 : 30);
        int accent = insufficient ? 0xFFFFA895 : MINT;
        graphics.fill(line, y, line + 2, y + result.size() * lineHeight, tried || insufficient ? accent : 0xFF668098);
        drawLines(graphics, result, y, tried || insufficient ? accent : 0xFFB3C7DB);
        graphics.fill(line, bottom - 38, right - 12, bottom - 37, 0xFF34495C);
    }

    private void drawLines(GuiGraphics graphics, List<FormattedCharSequence> lines, int y, int color) {
        for (var line : lines) {
            graphics.drawString(font, line, left + 18, y, color);
            y += lineHeight;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        AbstractWidget focus = tried ? next : target;
        if (search != null && !tried && searchTerm.isBlank()) focus = search;
        int x = focus.getX();
        int y = focus.getY();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        graphics.renderOutline(x - 2, y - 2, focus.getWidth() + 4, focus.getHeight() + 4, tried ? MINT : GOLD);
        // 独立绘制的像素指针，位置只由目标控件和动画时间决定。
        int offset = (int) (2.5 * Math.sin(Util.getMillis() / 180.0));
        drawPointer(graphics, x + focus.getWidth() - 9 + offset, y + focus.getHeight() - 5 + offset);
        graphics.pose().popPose();
    }

    private static final String[] POINTER = {
            "#", "##", "#.#", "#..#", "#...#", "#....#", "#.....#",
            "#......#", "#...####", "#.#..#", "## #..#", "#   #.#", "    ##"
    };

    private static void drawPointer(GuiGraphics graphics, int x, int y) {
        for (int row = 0; row < POINTER.length; row++) {
            String pixels = POINTER[row];
            for (int col = 0; col < pixels.length(); col++) {
                char pixel = pixels.charAt(col);
                if (pixel == ' ') continue;
                graphics.fill(x + col, y + row, x + col + 1, y + row + 1,
                        pixel == '#' ? 0xFF141414 : GOLD);
            }
        }
    }
}
