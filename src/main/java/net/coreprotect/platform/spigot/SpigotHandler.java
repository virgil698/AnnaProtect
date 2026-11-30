package net.coreprotect.platform.spigot;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;

import org.bukkit.DyeColor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;

import net.coreprotect.config.Config;
import net.coreprotect.model.entity.VillagerReputationData;
import net.coreprotect.utility.Chat;
import net.coreprotect.utility.Color;
import net.coreprotect.utility.ItemUtils;
import net.coreprotect.utility.StringUtils;
import net.coreprotect.utility.Util;
import net.coreprotect.utility.ErrorReporter;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ItemTag;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.TranslatableComponent;
import net.md_5.bungee.api.chat.hover.content.Item;
import net.md_5.bungee.api.chat.hover.content.Text;

public class SpigotHandler extends SpigotAdapter implements SpigotInterface {

    public static ChatColor DARK_AQUA = ChatColor.of("#31b0e8");

    public SpigotHandler() {
        Color.DARK_AQUA = SpigotHandler.DARK_AQUA.toString();
    }

    @Override
    public DyeColor getCushionColor(Entity entity) {
        try {
            Object handle = entity.getClass().getMethod("getHandle").invoke(entity);
            Object color = handle.getClass().getMethod("getColor").invoke(handle);
            int id = ((Number) color.getClass().getMethod("getId").invoke(color)).intValue();
            return DyeColor.getByWoolData((byte) id);
        }
        catch (ReflectiveOperationException e) {
            ErrorReporter.report(e);
            return null;
        }
    }

    @Override
    public void setCushionColor(Entity entity, DyeColor color) {
        try {
            Object handle = entity.getClass().getMethod("getHandle").invoke(entity);
            Class<?> colorClass = handle.getClass().getMethod("getColor").getReturnType();
            Object value = colorClass.getMethod("byId", int.class).invoke(null, (int) color.getWoolData());
            handle.getClass().getMethod("setColor", colorClass).invoke(handle, value);
        }
        catch (ReflectiveOperationException e) {
            ErrorReporter.report(e);
        }
    }

    @Override
    public void addHoverComponent(Object message, String[] data) {
        try {
            if (Config.getGlobal().HOVER_EVENTS) {
                String tooltipText = data[1]; // text displayed inside tooltip
                TextComponent component = new TextComponent();
                addRichText(component, data[2]);
                // BaseComponent[] displayComponent = TextComponent.fromLegacyText(processComponent(tooltipText));

                if (tooltipText.contains(Color.MAGIC)) {
                    tooltipText = tooltipText.replace(Color.MAGIC, "");

                    // to-do
                    /*
                    ComponentBuilder formattedComponent = new ComponentBuilder();
                    StringBuilder messageTest = new StringBuilder();
                    String colorChar = String.valueOf(ChatColor.COLOR_CHAR);
                    boolean isObfuscated = false;

                    String[] tooltip = tooltipText.split(colorChar);
                    for (String splitText : tooltip) {
                        boolean setObfuscated = splitText.startsWith("k");
                        splitText = setObfuscated ? splitText.substring(1) : (splitText.length() > 0 ? colorChar : "") + splitText;
                        if ((setObfuscated && !isObfuscated) || (!setObfuscated && isObfuscated)) {
                            formattedComponent.append(TextComponent.fromLegacyText(processComponent(messageTest.toString())));
                            formattedComponent.obfuscated(false); // setObfuscated
                            formattedComponent.append(TextComponent.fromLegacyText(processComponent(splitText)));
                            messageTest.setLength(0);
                            isObfuscated = !isObfuscated;
                        }
                        else {
                            messageTest.append(splitText);
                        }
                    }

                    if (messageTest.length() > 0) {
                        formattedComponent.append(TextComponent.fromLegacyText(processComponent(messageTest.toString())));
                    }

                    displayComponent = formattedComponent.create();
                    */
                }

                TextComponent displayText = new TextComponent();
                addRichText(displayText, processComponent(tooltipText));
                BaseComponent[] displayComponent = new BaseComponent[] { displayText };
                component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(displayComponent)));
                ((TextComponent) message).addExtra(component);
            }
            else {
                super.addHoverComponent(message, data);
            }
        }
        catch (Exception e) {
            ErrorReporter.report(e);
        }
    }

    @Override
    public void setHoverEvent(Object component, String text) {
        if (Config.getGlobal().HOVER_EVENTS) {
            TextComponent displayText = new TextComponent();
            addRichText(displayText, text);
            ((TextComponent) component).setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(new BaseComponent[] { displayText })));
        }
    }

    @Override
    public void sendComponent(CommandSender sender, String string, String bypass) {
        TextComponent message = new TextComponent();
        StringBuilder builder = new StringBuilder();

        if (sender instanceof ConsoleCommandSender) {
            string = string.replace(SpigotHandler.DARK_AQUA.toString(), ChatColor.DARK_AQUA.toString());
        }

        Matcher matcher = Util.tagParser.matcher(string);
        while (matcher.find()) {
            String value = matcher.group(1);
            if (value != null) {
                if (builder.length() > 0) {
                    addBuilder(message, builder);
                }

                String[] data = value.split("\\|", 3);
                if (data[0].equals(Chat.COMPONENT_COMMAND)) {
                    TextComponent component = new TextComponent();
                    addRichText(component, data[2]);
                    component.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, data[1]));
                    SpigotAdapter.ADAPTER.setHoverEvent(component, StringUtils.hoverCommandFilter(data[1]));
                    message.addExtra(component);
                }
                else if (data[0].equals(Chat.COMPONENT_POPUP)) {
                    SpigotAdapter.ADAPTER.addHoverComponent(message, data);
                }
                else if (data[0].equals(Chat.COMPONENT_ITEM)) {
                    TextComponent component = new TextComponent();
                    addRichText(component, data[2]);
                    addItemHoverEvent(component, data[1]);
                    message.addExtra(component);
                }
                else if (data[0].equals(Chat.COMPONENT_COPY)) {
                    TextComponent component = new TextComponent();
                    addRichText(component, data[2]);
                    try {
                        component.setClickEvent(new ClickEvent(ClickEvent.Action.valueOf("COPY_TO_CLIPBOARD"), data[1].replace(Chat.COMPONENT_PIPE, "|")));
                    }
                    catch (Exception ignored) {
                        component.setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, data[1].replace(Chat.COMPONENT_PIPE, "|")));
                    }
                    message.addExtra(component);
                }
            }
            else {
                builder.append(matcher.group(2));
            }
        }

        if (builder.length() > 0) {
            addBuilder(message, builder);
        }

        if (bypass != null) {
            message.addExtra(bypass);
        }

        sender.spigot().sendMessage(message);
    }

    @Override
    public boolean setVillagerReputations(Villager villager, List<?> reputations) {
        try {
            Class<?> reputationTypeClass = Class.forName("org.bukkit.entity.Villager$ReputationType");
            Method setReputation = villager.getClass().getMethod("setReputation", UUID.class, reputationTypeClass, int.class);

            for (Object reputationObject : reputations) {
                VillagerReputationData data = VillagerReputationData.parse(reputationObject);
                if (data == null) {
                    continue;
                }

                for (VillagerReputationData.Value value : data.values()) {
                    Object type = parseEnumValue(reputationTypeClass, value.type());
                    if (type != null) {
                        setReputation.invoke(villager, data.uuid(), type, value.amount());
                    }
                }
            }

            return true;
        }
        catch (Exception e) {
            return false;
        }
    }

    @Override
    public Object getVillagerGossipDecayTime(Villager villager) {
        return invokeNoArgumentMethod(villager, "getGossipDecayTime");
    }

    @Override
    public void setVillagerGossipDecayTime(Villager villager, Object value) {
        if (value instanceof Number) {
            try {
                villager.getClass().getMethod("setGossipDecayTime", long.class).invoke(villager, ((Number) value).longValue());
            }
            catch (Exception e) {
            }
        }
    }

    private static void addBuilder(TextComponent message, StringBuilder builder) {
        addRichText(message, builder.toString());
        builder.setLength(0);
    }

    private static void addItemHoverEvent(TextComponent component, String hoverData) {
        if (!Config.getGlobal().HOVER_EVENTS) {
            return;
        }

        int separator = hoverData.indexOf(',');
        String id = separator < 0 ? hoverData : hoverData.substring(0, separator);
        String fallbackTooltip = separator < 0 ? "" : hoverData.substring(separator + 1);
        try {
            ItemStack item = ItemUtils.getGivableItem(Integer.parseInt(id));
            if (item == null) {
                SpigotAdapter.ADAPTER.setHoverEvent(component, fallbackTooltip.replace(Chat.COMPONENT_PIPE, "|"));
                return;
            }

            net.kyori.adventure.text.event.HoverEvent.ShowItem hoverItem = item.asHoverEvent().value();
            net.kyori.adventure.nbt.api.BinaryTagHolder nbt = hoverItem.nbt();
            ItemTag itemTag = nbt == null ? null : ItemTag.ofNbt(nbt.string());
            component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new Item(hoverItem.item().asString(), hoverItem.count(), itemTag)));
        }
        catch (Exception e) {
            SpigotAdapter.ADAPTER.setHoverEvent(component, fallbackTooltip.replace(Chat.COMPONENT_PIPE, "|"));
        }
    }

    static void addRichText(TextComponent message, String text) {
        LegacyFormatting formatting = new LegacyFormatting();
        int offset = 0;
        while (offset < text.length()) {
            int start = text.indexOf(Chat.TRANSLATION_TAG_OPEN, offset);
            if (start < 0) {
                addLegacyText(message, formatting.prefix() + text.substring(offset));
                return;
            }
            if (start > offset) {
                String legacyText = text.substring(offset, start);
                addLegacyText(message, formatting.prefix() + legacyText);
                formatting.consume(legacyText);
            }
            int end = text.indexOf(Chat.TRANSLATION_TAG_CLOSE, start + 1);
            if (end < 0) {
                addLegacyText(message, formatting.prefix() + text.substring(start));
                return;
            }
            String data = text.substring(start + Chat.TRANSLATION_TAG_OPEN.length(), end);
            int separator = data.indexOf('|');
            String key = separator < 0 ? data : data.substring(0, separator);
            String fallback = separator < 0 ? data : data.substring(separator + 1);
            try {
                TranslatableComponent translated = new TranslatableComponent(key);
                setTranslationFallback(translated, fallback);
                formatting.apply(translated);
                message.addExtra(translated);
            }
            catch (Exception exception) {
                addLegacyText(message, fallback);
            }
            offset = end + Chat.TRANSLATION_TAG_CLOSE.length();
        }
    }

    private static void setTranslationFallback(TranslatableComponent component, String fallback) {
        try {
            component.getClass().getMethod("setFallback", String.class).invoke(component, fallback);
        }
        catch (Exception ignored) {
            // Older Spigot versions do not expose the fallback field.
        }
    }

    private static final class LegacyFormatting {
        private ChatColor color;
        private boolean bold;
        private boolean italic;
        private boolean underlined;
        private boolean strikethrough;
        private boolean obfuscated;

        private void consume(String text) {
            for (int i = 0; i + 1 < text.length(); i++) {
                if (text.charAt(i) != ChatColor.COLOR_CHAR) {
                    continue;
                }

                char code = Character.toLowerCase(text.charAt(i + 1));
                if (code == 'x' && i + 13 < text.length()) {
                    StringBuilder hex = new StringBuilder(6);
                    boolean valid = true;
                    for (int position = i + 2; position <= i + 12; position += 2) {
                        if (text.charAt(position) != ChatColor.COLOR_CHAR) {
                            valid = false;
                            break;
                        }
                        hex.append(text.charAt(position + 1));
                    }
                    if (valid) {
                        try {
                            setColor(ChatColor.of("#" + hex));
                            i += 13;
                            continue;
                        }
                        catch (IllegalArgumentException ignored) {
                        }
                    }
                }

                ChatColor legacy = ChatColor.getByChar(code);
                if (legacy == null) {
                    continue;
                }
                if (legacy == ChatColor.RESET) {
                    reset();
                }
                else if (legacy == ChatColor.BOLD) {
                    bold = true;
                }
                else if (legacy == ChatColor.ITALIC) {
                    italic = true;
                }
                else if (legacy == ChatColor.UNDERLINE) {
                    underlined = true;
                }
                else if (legacy == ChatColor.STRIKETHROUGH) {
                    strikethrough = true;
                }
                else if (legacy == ChatColor.MAGIC) {
                    obfuscated = true;
                }
                else {
                    setColor(legacy);
                }
                i++;
            }
        }

        private void setColor(ChatColor value) {
            color = value;
            bold = false;
            italic = false;
            underlined = false;
            strikethrough = false;
            obfuscated = false;
        }

        private void reset() {
            color = null;
            bold = false;
            italic = false;
            underlined = false;
            strikethrough = false;
            obfuscated = false;
        }

        private String prefix() {
            StringBuilder result = new StringBuilder();
            if (color != null) {
                result.append(color);
            }
            if (obfuscated) {
                result.append(ChatColor.MAGIC);
            }
            if (bold) {
                result.append(ChatColor.BOLD);
            }
            if (strikethrough) {
                result.append(ChatColor.STRIKETHROUGH);
            }
            if (underlined) {
                result.append(ChatColor.UNDERLINE);
            }
            if (italic) {
                result.append(ChatColor.ITALIC);
            }
            return result.toString();
        }

        private void apply(BaseComponent component) {
            component.setColor(color);
            component.setBold(bold);
            component.setItalic(italic);
            component.setUnderlined(underlined);
            component.setStrikethrough(strikethrough);
            component.setObfuscated(obfuscated);
        }
    }

    private static void addLegacyText(TextComponent message, String text) {
        if (text.isEmpty()) {
            return;
        }
        String[] splitBuilder = text.split(SpigotHandler.DARK_AQUA.toString(), -1);
        for (int i = 0; i < splitBuilder.length; i++) {
            if (i > 0) {
                TextComponent textComponent = new TextComponent(splitBuilder[i]);
                textComponent.setColor(SpigotHandler.DARK_AQUA);
                message.addExtra(textComponent);
            }
            else {
                message.addExtra(splitBuilder[i]);
            }
        }
    }

    private static Object invokeNoArgumentMethod(Object target, String methodName) {
        try {
            return target.getClass().getMethod(methodName).invoke(target);
        }
        catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Object parseEnumValue(Class<?> enumClass, String value) {
        try {
            return Enum.valueOf((Class<? extends Enum>) enumClass.asSubclass(Enum.class), value);
        }
        catch (Exception e) {
            return null;
        }
    }

}
