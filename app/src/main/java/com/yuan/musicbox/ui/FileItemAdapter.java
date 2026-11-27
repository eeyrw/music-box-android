package com.yuan.musicbox.ui;
import com.yuan.musicbox.R;
import com.yuan.musicbox.model.FileItem;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 支持搜索过滤的曲库列表适配器。 */
final class FileItemAdapter extends ArrayAdapter<FileItem> {

    private final int resourceId;
    private final List<FileItem> originalList;
    private final List<FileItem> displayList;

    private static final class ViewHolder {
        TextView name;
    }

    FileItemAdapter(Context context, int resourceId, List<FileItem> data) {
        super(context, resourceId, new ArrayList<>(data));
        this.resourceId = resourceId;
        this.originalList = new ArrayList<>(data);
        this.displayList = new ArrayList<>(data);
    }

    @Override
    public int getCount() {
        return displayList.size();
    }

    @Override
    public FileItem getItem(int position) {
        return displayList.get(position);
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = LayoutInflater.from(getContext())
                    .inflate(resourceId, parent, false);
            holder = new ViewHolder();
            holder.name = convertView.findViewById(R.id.fileName);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        holder.name.setText(getItem(position).getName());
        return convertView;
    }

    /** 搜索过滤。 */
    void filter(String keyword) {
        displayList.clear();

        if (keyword == null || keyword.isEmpty()) {
            displayList.addAll(originalList);
        } else {
            String lower = keyword.toLowerCase(Locale.ROOT);
            for (FileItem item : originalList) {
                if (item.getName().toLowerCase(Locale.ROOT).contains(lower)) {
                    displayList.add(item);
                }
            }
        }
        notifyDataSetChanged();
    }
}
