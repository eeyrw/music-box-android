package com.yuan.musicbox.ui;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.yuan.musicbox.skin.SkinPreferences;

/**
 * 所有界面共用的基类：创建时套用皮肤主题，皮肤变更后自动重建。
 */
public class BaseActivity extends AppCompatActivity {

    private String appliedSkin;
    private boolean skinRecreatePending;

    protected boolean isSkinRecreatePending() {
        return skinRecreatePending;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        appliedSkin = SkinPreferences.getKey(this);
        setTheme(SkinPreferences.themeRes(this));
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String current = SkinPreferences.getKey(this);
        if (!current.equals(appliedSkin)
                && !isFinishing()
                && !isChangingConfigurations()) {
            appliedSkin = current;
            skinRecreatePending = true;
            recreate();
        }
    }
}
