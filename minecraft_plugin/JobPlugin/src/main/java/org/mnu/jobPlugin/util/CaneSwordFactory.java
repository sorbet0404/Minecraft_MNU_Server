package org.mnu.jobPlugin.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.UUID;

public final class CaneSwordFactory {

    /** 공통 “케인 소드” 색상 */
    public static final String HEX_CANE = "#FAC608";

    /** 플레이어 기본 공격력(대부분 1.0). 최종 공격력을 정확히 맞추려면 desired-BASE_AD로 보정 */
    private static final double BASE_AD = 1.0;

    /** 라인업: 재질명/색/목표 공격력(최종표시) */
    public enum CaneType {
        WOOD     (0, "나무",       "#6f4f28", 4.0),
        STONE    (1, "돌",         "#B8B7C1", 5.0),
        IRON     (2, "철",         "#FFFA8A", 6.0),
        GOLD     (3, "금",         "#FFD700", 4.0),
        DIAMOND  (4, "다이아몬드", "#B9F2FF", 7.0),
        NETHERITE(5, "네더라이트", "#4D494D", 8.0);

        public final int id;
        public final String materialName;
        public final String materialHex;
        public final double targetAttack; // 최종으로 보이길 원하는 공격력

        CaneType(int id, String materialName, String materialHex, double targetAttack) {
            this.id = id; this.materialName = materialName; this.materialHex = materialHex; this.targetAttack = targetAttack;
        }
        public static CaneType byId(int id) {
            for (CaneType t : values()) if (t.id == id) return t;
            return WOOD;
        }
        public static CaneType byNameIgnoreCase(String s) {
            if (s == null) return null;
            s = s.trim().toLowerCase();
            for (CaneType t : values()) {
                if (t.name().toLowerCase().equals(s)) return t;                    // enum 영문 키
                if (t.materialName.toLowerCase().equals(s)) return t;              // 한글 재질명
            }
            return null;
        }
    }

    private static final int SCHEMA_VERSION = 1;

    private static JavaPlugin plugin;
    private static NamespacedKey KEY_FLAG;   // byte 1이면 케인
    private static NamespacedKey KEY_TYPE;   // int CaneType.id
    private static NamespacedKey KEY_VER;    // int 스키마 버전

    private CaneSwordFactory() {}

    /** 반드시 onEnable()에서 1회 호출 */
    public static void init(JavaPlugin pl) {
        plugin = Objects.requireNonNull(pl);
        KEY_FLAG = new NamespacedKey(pl, "is_cane_sword");
        KEY_TYPE = new NamespacedKey(pl, "cane_type");
        KEY_VER  = new NamespacedKey(pl, "cane_schema");
    }

    /** 기본(나무) 케인 지급 */
    public static ItemStack create() { return create(CaneType.WOOD); }

    /** 타입 지정 케인 지급 */
    public static ItemStack create(CaneType type) {
        ItemStack item = new ItemStack(Material.STICK);
        ItemMeta meta = item.getItemMeta();

        // 이름: [재질(각 HEX)] + [케인 소드(HEX_CANE)]
        Component name = Component.text(type.materialName).color(TextColor.fromHexString(type.materialHex))
                .append(Component.text(" 케인 소드").color(TextColor.fromHexString(HEX_CANE)));
        meta.displayName(name);

        // 보기용 glint: 스틱에 LUCK 인첸트 → 효과 없음(연출만)
        try {
            meta.addEnchant(Enchantment.LUCK_OF_THE_SEA, 1, true);
            // glint를 보여주려면 HIDE_ENCHANTS를 숨기지 않습니다.
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        } catch (Throwable ignored) {}

        // 공격력/공격속도 부여
        try {
            // 최종 공격력(targetAttack)이 정확히 되도록 보정(ADD_NUMBER는 플레이어 기본값과 합산됨)
            double addNumber = Math.max(0.0, type.targetAttack - BASE_AD);
            meta.addAttributeModifier(
                    Attribute.GENERIC_ATTACK_DAMAGE,
                    new AttributeModifier(
                            UUID.fromString("11111111-2222-3333-4444-5555555555" + type.id), // 유형별 고정 UUID
                            "cane.atk." + type.name().toLowerCase(),
                            addNumber,
                            AttributeModifier.Operation.ADD_NUMBER,
                            EquipmentSlot.HAND));

            // 모든 케인 공통: 검 체감(-2.4)
            meta.addAttributeModifier(
                    Attribute.GENERIC_ATTACK_SPEED,
                    new AttributeModifier(
                            UUID.fromString("66666666-7777-8888-9999-aaaaaaaaaaa" + type.id),
                            "cane.as",
                            -2.4,
                            AttributeModifier.Operation.ADD_NUMBER,
                            EquipmentSlot.HAND));
        } catch (Throwable ignored) {}

        // PDC 식별자
        meta.getPersistentDataContainer().set(KEY_FLAG, PersistentDataType.BYTE, (byte)1);
        meta.getPersistentDataContainer().set(KEY_TYPE, PersistentDataType.INTEGER, type.id);
        meta.getPersistentDataContainer().set(KEY_VER,  PersistentDataType.INTEGER, SCHEMA_VERSION);

        item.setItemMeta(meta);
        return item;
    }

    /** 케인 소드 여부 */
    public static boolean isCaneSword(ItemStack stack) {
        if (stack == null || stack.getType() != Material.STICK || !stack.hasItemMeta()) return false;
        ItemMeta meta = stack.getItemMeta();
        Byte flag = meta.getPersistentDataContainer().get(KEY_FLAG, PersistentDataType.BYTE);
        if (flag != null && flag == (byte)1) return true;

        // (레거시) 이름 평문 후방일치
        try {
            Component comp = meta.displayName();
            if (comp != null) {
                String plain = PlainTextComponentSerializer.plainText().serialize(comp);
                return plain.endsWith(" 케인 소드");
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /** 케인 타입 읽기 (없으면 WOOD) */
    public static CaneType getType(ItemStack stack) {
        if (stack == null || stack.getType() != Material.STICK || !stack.hasItemMeta()) return CaneType.WOOD;
        Integer id = stack.getItemMeta().getPersistentDataContainer().get(KEY_TYPE, PersistentDataType.INTEGER);
        return CaneType.byId(id != null ? id : 0);
    }

    /** 특정 타입만 허용 */
    public static boolean isCaneSword(ItemStack stack, CaneType type) {
        return isCaneSword(stack) && getType(stack) == type;
    }

    /** 스키마 버전 읽기 */
    public static int getSchema(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return 0;
        Integer v = stack.getItemMeta().getPersistentDataContainer().get(KEY_VER, PersistentDataType.INTEGER);
        return v != null ? v : 0;
    }
}
