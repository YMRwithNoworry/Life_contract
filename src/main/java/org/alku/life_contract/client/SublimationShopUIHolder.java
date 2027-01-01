package org.alku.life_contract.client;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.alku.life_contract.NetworkHandler;
import org.alku.life_contract.accessory.AccessoryCatalog;
import org.alku.life_contract.accessory.AccessoryDefinition;
import org.alku.life_contract.market.MineralSalePayload;
import org.alku.life_contract.market.MineralSales;
import org.alku.life_contract.market.MineralSales.Offer;
import org.alku.life_contract.market.ShopCatalog;
import org.alku.life_contract.market.ShopCategory;
import org.alku.life_contract.market.ShopFeedbackPayload;
import org.alku.life_contract.market.ShopProduct;
import org.alku.life_contract.market.ShopPurchasePayload;
import org.alku.life_contract.market.SublimationAccount;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 升华商店界面。
 * <p>
 * 按玩家打开商店后的思考顺序组织信息：
 * <ol>
 *     <li><b>我有什么升华</b>：标题右侧常驻余额，兑换后立刻刷新；</li>
 *     <li><b>我能买什么</b>：顶部分类标签（补给/装备/战斗/弹药/饰品/特殊/出售），
 *         每行左边物品图标、右边"价格 + 兑换"，一眼扫完；</li>
 *     <li><b>买这个有什么用</b>：悬停整行弹出用途说明 + 数量 + 价格；</li>
 *     <li><b>我是否买得起</b>：买不起的行整体变灰、按钮变暗，点了也会告诉你还差多少。</li>
 * </ol>
 * 交互：左键买 1 份，右键一次买 5 份（服务端会按余额与背包空间夹住）；
 * 兑换结果同时显示在界面底部状态行与聊天栏。
 * <p>
 * 界面代码不引用任何客户端专属 API（不使用 {@code Minecraft.getInstance()}），
 * 因此服务端构造同一套 UI 时也不会出错。
 */
public final class SublimationShopUIHolder implements PlayerUIMenuType.PlayerUIHolder {
    public static final ResourceLocation UI_ID = ResourceLocation.fromNamespaceAndPath("life_contract", "sublimation_shop");

    /**
     * 界面铺满整个屏幕，所以这里只定义"固定高度的几条"，其余全部按百分比 / flexGrow 伸展：
     * <pre>
     * 标题(9) → 分类标签(16) → 搜索筛选(18) → 商品列表(flexGrow，吃掉剩余高度，可滚动) → 状态行(9) → 返回(18)
     * </pre>
     * 列表区高度不再写死：屏幕有多高就显示多少行，超出的部分交给滚动条，不会被下边缘裁掉。
     */
    private static final int PANEL_PADDING = 6;
    private static final int PANEL_GAP = 4;
    /** MC 字体一行的高度。 */
    private static final int LABEL_HEIGHT = 9;
    private static final int TAB_HEIGHT = 16;
    private static final int TAB_GAP = 2;
    private static final int ROW_HEIGHT = 22;
    private static final int ROW_GAP = 3;
    private static final int ICON_SIZE = 18;
    private static final int BUY_BUTTON_WIDTH = 90;
    private static final int FOOTER_HEIGHT = 18;
    /**
     * 标题右侧余额区的固定宽度。
     * <p>
     * 必须给宽度：flex 行里没设宽度的文本元素会被压成极窄的一条，文字会竖着折行画到面板外面去。
     */
    private static final int BALANCE_WIDTH = 158;
    /** 余额与可购买状态的刷新间隔（tick）。 */
    private static final int REFRESH_TICKS = 5;
    /** 右键一次买几份。 */
    private static final int QUICK_BUNDLES = 5;

    // ==================== 服务端反馈（跨界面实例共享） ====================

    private static String feedbackText = "";
    private static boolean feedbackSuccess = true;
    private static int feedbackRevision;
    private int lastSeenFeedbackRevision = feedbackRevision;

    /** 由 {@code ShopFeedbackPayload} 的客户端处理器调用。 */
    public static void showFeedback(ShopFeedbackPayload payload) {
        feedbackText = payload.text();
        feedbackSuccess = payload.success();
        feedbackRevision++;
    }

    private final Player owner;
    private final List<RowBinding> rowBindings = new ArrayList<>();
    private final Map<ShopCategory, Button> tabButtons = new EnumMap<>(ShopCategory.class);

    private ShopCategory selected = ShopCategory.SURVIVAL;
    private Label balanceLabel;
    private Label statusLabel;
    private final Map<String, ShopProduct> products;
    private TextField search;
    private Button filter;
    private List<Offer> offers = List.of();
    private Offer confirming;
    private boolean wholeStack;
    private String query = "";
    private boolean affordableOnly;
    private long displayedBalance = -1;
    private int inventoryRevision;
    private ScrollerView listScroller;
    private AccessoryDetailCard detailCard;
    private UIElement detailRoot;
    private int lastRefreshTick = -1000;

    public SublimationShopUIHolder(Player player) {
        owner = player;
        products = ShopCatalog.indexFor(player);
    }

    public ShopProduct productById(String id) {
        return products.get(id);
    }

    /** 一行商品上需要随余额变化的两个控件。 */
    private record RowBinding(ShopProduct product, Label name, Button buy) {
    }

    @Override
    public ModularUI createUI(Player player) {
        // 铺满整个屏幕：根元素与面板都按百分比伸展，只有列表区吃 flexGrow，
        // 于是"屏幕有多大，列表就有多高"，任何内容都不会被窗口下边缘裁掉。
        UIElement root = new UIElement();
        root.getLayout().widthPercent(100).heightPercent(100);
        root.getLayout().flexDirection(FlexDirection.COLUMN);

        UIElement panel = new UIElement();
        panel.getLayout().widthPercent(100).heightPercent(100);
        panel.getLayout().paddingAll(PANEL_PADDING).gapAll(PANEL_GAP);
        panel.getLayout().flexDirection(FlexDirection.COLUMN);
        panel.addClass("panel_bg");

        panel.addChildren(buildHeader(player), buildTabs(), buildFilters(), buildListArea(),
                buildStatusLine(), buildBackButton());
        root.addChild(panel);

        if (player.level().isClientSide()) rebuildRows(player);

        // 余额、可购买状态与服务端反馈都会变，按固定间隔刷新即可
        root.addEventListener(UIEvents.TICK, event -> refresh());
        return new ModularUI(UI.of(root,
                List.of(StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.GDP)),
                UiLayout.fillScreen()), player);
    }

    @Override
    public boolean isStillValid(Player player) {
        return player == owner && player.isAlive();
    }

    // ==================== 结构 ====================

    /** 标题 + 升华余额：打开商店第一眼就该知道自己有多少钱。 */
    private UIElement buildHeader(Player player) {
        UIElement header = new UIElement();
        header.getLayout().widthPercent(100).height(LABEL_HEIGHT);
        header.getLayout().flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER);

        Label title = new Label().setValue(
                Component.translatable("gui.life_contract.shop.title").withStyle(ChatFormatting.GOLD));
        // minWidth(0)：标题允许被压缩，避免它把右边的余额挤出面板
        title.getLayout().flexGrow(1).minWidth(0);
        UiLayout.wrapText(title);

        // 余额给固定宽度且不折行：flex 行里"没宽度"的文本会被压成一条竖线
        balanceLabel = new Label().setValue(balanceText(SublimationAccount.balance(player)));
        balanceLabel.getLayout().width(BALANCE_WIDTH);

        header.addChildren(title, balanceLabel);
        return header;
    }

    /** 分类标签：每个分类一个按钮，选中的高亮。 */
    private UIElement buildTabs() {
        UIElement tabs = new UIElement();
        tabs.getLayout().widthPercent(100).height(TAB_HEIGHT);
        tabs.getLayout().flexDirection(FlexDirection.ROW).gapAll(TAB_GAP);

        for (ShopCategory category : ShopCategory.values()) {
            Button tab = new Button().setText(Component.literal(""));
            tab.getLayout().flexGrow(1).height(TAB_HEIGHT);
            tab.setOnClick(event -> selectCategory(category));
            tabButtons.put(category, tab);
            tabs.addChild(tab);
        }
        return tabs;
    }

    private UIElement buildFilters() {
        UIElement bar = new UIElement();
        bar.getLayout().widthPercent(100).height(18).flexShrink(0).gapAll(TAB_GAP)
                .flexDirection(FlexDirection.ROW);
        search = new TextField();
        search.getLayout().flexGrow(1).minWidth(0).height(18);
        search.textFieldStyle(style -> style.placeholder(Component.translatable("gui.life_contract.shop.search")));
        search.setTextResponder(text -> {
            String normalized = text.strip().toLowerCase(Locale.ROOT);
            if (query.equals(normalized)) return;
            query = normalized;
            resetList();
        });

        Button clear = new Button().setText(Component.literal("×"));
        clear.getLayout().width(18).height(18);
        clear.setOnClick(event -> search.setText("", true));

        filter = new Button().setText(filterText());
        filter.getLayout().width(BUY_BUTTON_WIDTH).height(18);
        filter.setOnClick(event -> {
            affordableOnly = !affordableOnly;
            filter.setText(filterText());
            resetList();
        });
        bar.addChildren(search, clear, filter);
        return bar;
    }

    private Component filterText() {
        return Component.translatable(affordableOnly ? "gui.life_contract.shop.affordable_on"
                : "gui.life_contract.shop.affordable").withStyle(affordableOnly ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    private void resetList() {
        confirming = null;
        showList();
        listScroller.verticalScroller.setNormalizedValue(0f, true);
        rebuildRows(owner);
    }

    /** 列表区：商品列表与饰品详情卡共用同一块空间，点详情卡的"关闭"再换回来。 */
    private UIElement buildListArea() {
        UIElement listArea = new UIElement();
        // 列表区是面板里唯一"会伸展"的一块：吃掉标题/标签/状态行/返回按钮之外的全部高度
        listArea.getLayout().widthPercent(100).flexGrow(1).flexBasis(0).minHeight(0);
        listArea.getLayout().flexDirection(FlexDirection.COLUMN);

        listScroller = UiLayout.verticalScroller();
        listScroller.getLayout().widthPercent(100).flexGrow(1).flexBasis(0);
        listScroller.scrollerStyle(style -> style.adaptiveHeight(false)
                .minScrollPixel(ROW_HEIGHT + ROW_GAP).maxScrollPixel(2 * ROW_HEIGHT + 2 * ROW_GAP));
        listScroller.verticalContainer.getLayout().minHeight(0);
        listScroller.viewPort.getLayout().minHeight(0).minWidth(0);
        // ScrollerView 用直接子元素的底边计算滚动范围，商品行不能随视口压缩。
        listScroller.viewContainer.getLayout().flexDirection(FlexDirection.COLUMN).gapAll(ROW_GAP);
        listScroller.verticalScroller.getLayout().width(10).flexShrink(0);
        listScroller.verticalScroller.scrollBar.getLayout().minHeight(10);

        detailCard = new AccessoryDetailCard(owner, this::showList);
        detailRoot = detailCard.element();
        hide(detailRoot);

        listArea.addChildren(listScroller, detailRoot);
        return listArea;
    }

    private UIElement buildStatusLine() {
        statusLabel = new Label().setValue(Component.translatable("gui.life_contract.shop.hint")
                .withStyle(ChatFormatting.GRAY));
        // 不写死高度：长消息（商品名 + 数量 + 花费）要能折到第二行，而不是被裁掉；
        // 高度自适应后，少占的那几像素会自动还给下面的商品列表。
        statusLabel.getLayout().widthPercent(100);
        UiLayout.wrapText(statusLabel);
        return statusLabel;
    }

    private UIElement buildBackButton() {
        Button back = new Button().setText(Component.translatable("gui.life_contract.shop.back"));
        back.getLayout().widthPercent(100).height(FOOTER_HEIGHT);
        back.setOnServerClick(event -> {
            if (owner instanceof ServerPlayer serverPlayer) {
                PlayerUIMenuType.openUI(serverPlayer, UpgradeHubUIHolder.UI_ID);
            }
        });
        return back;
    }

    // ==================== 列表 ====================

    private void selectCategory(ShopCategory category) {
        selected = category;
        boolean selling = category == ShopCategory.SELL;
        if (selling) hide(filter);
        else show(filter);
        statusLabel.setValue(Component.translatable(selling ? "gui.life_contract.shop.sell_hint"
                : "gui.life_contract.shop.hint").withStyle(ChatFormatting.GRAY));
        query = "";
        search.setText("", false);
        resetList();
    }

    private void rebuildRows(Player player) {
        rowBindings.clear();

        long balance = SublimationAccount.balance(player);
        String currentSection = null;
        displayedBalance = balance;
        inventoryRevision = player.getInventory().getTimesChanged();
        if (selected == ShopCategory.SELL) {
            rebuildOffers(MineralSales.offers(player));
            return;
        }
        listScroller.clearAllScrollViewChildren();
        for (ShopProduct product : products.values()) {
            if (!matchesSearch(product)) {
                continue;
            }
            if (affordableOnly && (product.price() > balance || !product.hasMaterials(player))) {
                continue;
            }
            if (product.sectionKey() != null && !product.sectionKey().equals(currentSection)) {
                currentSection = product.sectionKey();
                listScroller.addScrollViewChild(sectionHeader(currentSection));
            }
            listScroller.addScrollViewChild(buildRow(product, balance));
        }

        if (rowBindings.isEmpty()) {
            Label empty = new Label().setValue(Component.translatable(
                    query.isEmpty() && !affordableOnly ? "gui.life_contract.shop.empty" : "gui.life_contract.shop.no_results")
                    .withStyle(ChatFormatting.GRAY));
            empty.getLayout().widthPercent(100);
            UiLayout.wrapText(empty);
            listScroller.addScrollViewChild(empty);
        }

        updateTabLabels();
    }

    private void rebuildOffers(List<Offer> current) {
        offers = current;
        listScroller.clearAllScrollViewChildren();
        boolean found = false;
        for (Offer offer : offers) {
            var stack = offer.icon();
            String name = stack.getHoverName().getString();
            if (!query.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(query)
                    && !offer.id().toString().contains(query)) continue;
            found = true;
            UIElement row = new UIElement();
            row.getLayout().widthPercent(100).height(ROW_HEIGHT).flexShrink(0)
                    .flexDirection(FlexDirection.ROW).gapAll(PANEL_GAP).alignItems(AlignItems.CENTER);
            UIElement icon = new UIElement();
            icon.getLayout().width(ICON_SIZE).height(ICON_SIZE).flexShrink(0);
            icon.style(style -> style.backgroundTexture(new ItemStackTexture(stack)));
            boolean pending = offer.equals(confirming);
            int quantity = pending && !wholeStack ? 1 : offer.count();
            Label label = new Label().setValue(Component.literal(name + " ×" + quantity)
                    .append(Component.translatable("gui.life_contract.shop.unit_price", offer.price())
                            .withStyle(ChatFormatting.GOLD)));
            label.getLayout().flexGrow(1).minWidth(0);
            UiLayout.wrapText(label);
            row.addChildren(icon, label);
            if (pending) {
                Button cancel = saleButton(Component.translatable("gui.life_contract.shop.cancel_sale"),
                        () -> selectOffer(null, false));
                Button confirm = saleButton(Component.translatable("gui.life_contract.shop.confirm_sale",
                        (long) quantity * offer.price()).withStyle(ChatFormatting.GREEN), () -> sell(offer));
                // 让确认键避开刚才点击的位置，双击不会直接卖出。
                if (wholeStack || offer.count() == 1) row.addChildren(confirm, cancel);
                else row.addChildren(cancel, confirm);
            } else {
                row.addChild(saleButton(Component.translatable("gui.life_contract.shop.sell_one"),
                        () -> selectOffer(offer, false)));
                if (offer.count() > 1) {
                    row.addChild(saleButton(Component.translatable("gui.life_contract.shop.sell_stack",
                            (long) offer.count() * offer.price()), () -> selectOffer(offer, true)));
                }
            }
            listScroller.addScrollViewChild(row);
        }
        if (!found) {
            listScroller.addScrollViewChild(sectionHeader(query.isEmpty()
                    ? "gui.life_contract.shop.no_minerals" : "gui.life_contract.shop.no_results"));
        }
        updateTabLabels();
    }

    private Button saleButton(Component text, Runnable action) {
        Button button = new Button().setText(text);
        button.getLayout().width(76).height(ROW_HEIGHT).flexShrink(0);
        button.setOnClick(event -> {
            if (event.button == 0) action.run();
        });
        return button;
    }

    private void selectOffer(Offer offer, boolean all) {
        confirming = offer;
        wholeStack = all;
        rebuildOffers(offers);
    }

    private void sell(Offer offer) {
        if (!offer.equals(confirming)) return;
        NetworkHandler.sendToServer(new MineralSalePayload(owner.containerMenu.containerId,
                offer.slot(), offer.id(), offer.count(), offer.price(), wholeStack));
        selectOffer(null, false);
    }

    private boolean matchesSearch(ShopProduct product) {
        if (query.isEmpty()) return product.category() == selected;
        return product.displayName().toLowerCase(Locale.ROOT).contains(query)
                || product.id().toLowerCase(Locale.ROOT).contains(query)
                || BuiltInRegistries.ITEM.getKey(product.template().getItem()).toString().contains(query);
    }

    private UIElement sectionHeader(String sectionKey) {
        Label header = new Label().setValue(Component.translatable(sectionKey).withStyle(ChatFormatting.GOLD));
        header.getLayout().widthPercent(100).flexShrink(0);
        UiLayout.wrapText(header);
        return header;
    }

    private UIElement buildRow(ShopProduct product, long balance) {
        UIElement row = new UIElement();
        row.getLayout().widthPercent(100).height(ROW_HEIGHT).flexShrink(0);
        row.getLayout().flexDirection(FlexDirection.ROW).gapAll(PANEL_GAP).alignItems(AlignItems.CENTER);

        Label name = new Label().setValue(nameText(product, balance));
        name.getLayout().flexGrow(1).minWidth(0);
        UiLayout.wrapText(name);

        Button buy = new Button().setText(buyText(product, balance));
        buy.getLayout().width(BUY_BUTTON_WIDTH).height(ROW_HEIGHT).flexShrink(0);
        buy.setOnClick(event -> requestPurchase(product, event.button == 1 ? QUICK_BUNDLES : 1));

        // 搜索和筛选只发生在客户端，图标不能向容器菜单注册动态物品槽。
        UIElement icon = new UIElement();
        icon.getLayout().width(ICON_SIZE).height(ICON_SIZE).flexShrink(0);
        icon.style(style -> style.backgroundTexture(new ItemStackTexture(product.template().copyWithCount(1))));
        row.addChildren(icon, name, buy);

        // 悬停整行：用途说明 + 数量 + 价格 + 当前是否买得起
        row.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            if (event.hoverTooltips == null) {
                return;
            }
            event.hoverTooltips = event.hoverTooltips.append(
                    tooltip(product, SublimationAccount.balance(owner)).toArray(new Component[0]));
        });

        // 饰品：左键名字打开详情卡（保留原有"查看完整机制"的入口）
        AccessoryDefinition accessory = AccessoryCatalog.of(product.template());
        if (accessory != null) {
            name.addEventListener(UIEvents.CLICK, event -> {
                if (event.button == 0) {
                    showDetail(accessory);
                }
            });
        }

        rowBindings.add(new RowBinding(product, name, buy));
        return row;
    }

    private void showDetail(AccessoryDefinition definition) {
        detailCard.show(definition);
        hide(listScroller);
        show(detailRoot);
    }

    private void showList() {
        hide(detailRoot);
        show(listScroller);
    }

    // ==================== 刷新 ====================

    private void refresh() {
        Player player = owner;
        if (!player.level().isClientSide()) {
            return;
        }
        if (player.tickCount - lastRefreshTick < REFRESH_TICKS && feedbackRevision == lastSeenFeedbackRevision) {
            return;
        }
        lastRefreshTick = player.tickCount;

        long balance = SublimationAccount.balance(player);
        if (selected == ShopCategory.SELL) {
            List<Offer> current = MineralSales.offers(player);
            if (!current.equals(offers)) {
                confirming = null;
                rebuildOffers(current);
            }
        }
        boolean materialsChanged = affordableOnly && selected != ShopCategory.SELL
                && (inventoryRevision != player.getInventory().getTimesChanged()
                || (feedbackRevision != lastSeenFeedbackRevision && feedbackSuccess));
        if (balance != displayedBalance || materialsChanged) {
            displayedBalance = balance;
            balanceLabel.setValue(balanceText(balance));
            if (affordableOnly && selected != ShopCategory.SELL) {
                rebuildRows(player);
            } else {
                for (RowBinding binding : rowBindings) {
                    binding.name().setValue(nameText(binding.product(), balance));
                    binding.buy().setText(buyText(binding.product(), balance));
                }
            }
        }

        if (feedbackRevision != lastSeenFeedbackRevision) {
            lastSeenFeedbackRevision = feedbackRevision;
            statusLabel.setValue(Component.literal((feedbackSuccess ? "§a" : "§c") + feedbackText));
        }
    }

    // ==================== 文案 ====================

    private static Component balanceText(long balance) {
        return Component.translatable("gui.life_contract.shop.balance", balance).withStyle(ChatFormatting.GOLD);
    }

    private static Component nameText(ShopProduct product, long balance) {
        String color = balance >= product.price() ? "§f" : "§8";
        return Component.literal(color + product.displayName() + " §7×" + product.quantity());
    }

    private static Component buyText(ShopProduct product, long balance) {
        return Component.translatable(product.isCraft() ? "gui.life_contract.shop.craft" : "gui.life_contract.shop.cost",
                product.price()).withStyle(balance >= product.price() ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY);
    }

    private static List<Component> tooltip(ShopProduct product, long balance) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("§f" + product.displayName() + " §7×" + product.quantity()));
        lines.add(Component.translatable(ShopCatalog.descriptionKey(product.descriptionKey()))
                .withStyle(ChatFormatting.GRAY));
        if (product.isCraft()) {
            product.ingredients().forEach((item, amount) -> lines.add(Component.literal("  ")
                    .append(item.getDescription()).append(" ×" + amount).withStyle(ChatFormatting.AQUA)));
        }
        lines.add(buyText(product, balance));
        lines.add(balance >= product.price()
                ? Component.translatable("gui.life_contract.shop.enough").withStyle(ChatFormatting.GREEN)
                : Component.translatable("gui.life_contract.shop.need_more", product.price() - balance)
                        .withStyle(ChatFormatting.RED));
        lines.add(Component.translatable("gui.life_contract.shop.tooltip_hint").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    private void updateTabLabels() {
        for (Map.Entry<ShopCategory, Button> entry : tabButtons.entrySet()) {
            boolean active = entry.getKey() == selected && (query.isEmpty() || selected == ShopCategory.SELL);
            entry.getValue().setText(Component.literal(
                    (active ? "§e§l" : "§7") + Component.translatable(entry.getKey().labelKey()).getString()));
        }
    }

    private static void requestPurchase(ShopProduct product, int bundles) {
        NetworkHandler.sendToServer(new ShopPurchasePayload(product.id(), bundles));
    }

    // ==================== 工具 ====================

    /** 从布局与渲染里同时摘掉（{@code setVisible} 只影响绘制，布局要靠 display）。 */
    private static void hide(UIElement element) {
        element.setVisible(false);
        element.setDisplay(TaffyDisplay.NONE);
    }

    private static void show(UIElement element) {
        element.setVisible(true);
        element.setDisplay(TaffyDisplay.FLEX);
    }
}
