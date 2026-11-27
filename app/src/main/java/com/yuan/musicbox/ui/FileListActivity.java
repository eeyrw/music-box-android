package com.yuan.musicbox.ui;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.TextView;

import com.yuan.musicbox.R;
import com.yuan.musicbox.model.FileItem;
import com.yuan.musicbox.skin.ThemeUtils;

import java.io.IOException;
import java.util.ArrayList;

public class FileListActivity extends BaseActivity {

    private FileItemAdapter adapter;
    private ListView listView;
    private View emptyView;
    private TextView tvCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_file_list);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        ArrayList<FileItem> fileList = new ArrayList<>();
        try {
            String[] midiFiles = getAssets().list("midi-sample");
            if (midiFiles != null) {
                for (String name : midiFiles) {
                    fileList.add(new FileItem(name, "midi-sample/" + name));
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        fileList.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));

        listView = findViewById(R.id.list_view);
        emptyView = findViewById(R.id.emptyView);
        tvCount = findViewById(R.id.tvCount);
        SearchView searchView = findViewById(R.id.search_view);

        @SuppressLint("DiscouragedApi")
        int searchTextId = getResources().getIdentifier("android:id/search_src_text", null, null);
        TextView searchText = searchView.findViewById(searchTextId);
        if (searchText != null) {
            searchText.setTextColor(ThemeUtils.color(this, R.attr.skinTextPrimary));
            searchText.setHintTextColor(ThemeUtils.color(this, R.attr.skinTextSecondary));
        }

        // 去掉系统 SearchView 自带的下划线，只保留统一搜索框表面
        @SuppressLint("DiscouragedApi")
        int searchPlateId = getResources().getIdentifier("android:id/search_plate", null, null);
        View searchPlate = searchView.findViewById(searchPlateId);
        if (searchPlate != null) {
            searchPlate.setBackground(null);
        }

        adapter = new FileItemAdapter(this, R.layout.file_item, fileList);
        listView.setAdapter(adapter);

        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                adapter.filter(query);
                updateResultState();
                return true;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                adapter.filter(newText);
                updateResultState();
                return true;
            }
        });

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view,
                                    int position, long id) {
                FileItem item = adapter.getItem(position);
                Intent result = new Intent();
                result.putExtra("filePath", item.getPath());
                setResult(RESULT_OK, result);
                finish();
            }
        });

        updateResultState();
    }

    private void updateResultState() {
        int count = adapter.getCount();
        boolean empty = count == 0;
        listView.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        tvCount.setText(getString(R.string.files_count, count));
    }
}
