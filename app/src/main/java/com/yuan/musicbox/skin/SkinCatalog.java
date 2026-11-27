package com.yuan.musicbox.skin;

import com.yuan.musicbox.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 皮肤目录：唯一数据源。设置页的条目也由此动态生成。
 */
public final class SkinCatalog {

    private static final List<SkinSpec> ALL = new ArrayList<>();
    private static final Map<String, SkinSpec> BY_KEY = new LinkedHashMap<>();

    static {
        add(new SkinSpec("amber", "琥珀 · 经典",
                R.style.AppTheme, new int[0], null));
        add(new SkinSpec("ocean", "海青 · 小鱼与气泡",
                R.style.AppTheme_Ocean,
                new int[]{R.drawable.sprite_fish}, SkinEffects.bubbles()));
        add(new SkinSpec("rose", "玫瑰 · 玫瑰与花瓣",
                R.style.AppTheme_Rose,
                new int[]{R.drawable.sprite_rose}, SkinEffects.petals()));
        add(new SkinSpec("forest", "森林 · 橡果与落叶",
                R.style.AppTheme_Forest,
                new int[]{R.drawable.sprite_acorn}, SkinEffects.leaves()));
        add(new SkinSpec("christmas", "圣诞 · 老人、雪人与圣诞树",
                R.style.AppTheme_Christmas,
                new int[]{
                        R.drawable.sprite_santa,
                        R.drawable.sprite_snowman,
                        R.drawable.sprite_xmas_tree,
                        R.drawable.sprite_gift,
                        R.drawable.sprite_ornament,
                        R.drawable.sprite_star
                },
                SkinEffects.snow(), SkinEffects.goldStars()));
        add(new SkinSpec("maple", "枫叶 · 枫叶与光尘",
                R.style.AppTheme_Maple,
                new int[]{R.drawable.sprite_maple, R.drawable.sprite_maple_gold},
                SkinEffects.motes()));
    }

    private SkinCatalog() {
    }

    private static void add(SkinSpec spec) {
        ALL.add(spec);
        BY_KEY.put(spec.key, spec);
    }

    public static List<SkinSpec> all() {
        return Collections.unmodifiableList(ALL);
    }

    public static SkinSpec byKey(String key) {
        SkinSpec spec = BY_KEY.get(key);
        return spec != null ? spec : BY_KEY.get(SkinPreferences.DEFAULT_KEY);
    }
}
