package com.thl.reader.adapter;

import android.content.Context;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.thl.reader.Config;

import com.thl.reader.R;
import com.thl.reader.db.BookCatalogue;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CatalogueAdapter extends BaseAdapter {
    /** “第23章 停在三点的钟” → 章号、标题 */
    private static final Pattern CHAPTER =
            Pattern.compile("(第\\s*[0-9零〇一二两三四五六七八九十百千万]+\\s*[章节回])[\\s\u3000:：、.]*(\\S.*)");

    private Context mContext;
    private List<BookCatalogue> bookCatalogueList;
    private Config config;
    private int currentCharter = 0;

    public CatalogueAdapter(Context context, List<BookCatalogue> bookCatalogueList) {
        mContext = context;
        this.bookCatalogueList = bookCatalogueList;
        config = config.getInstance();
    }

    @Override
    public int getCount() {
        return bookCatalogueList.size();
    }

    @Override
    public Object getItem(int position) {
        return bookCatalogueList.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    public void setCharter(int charter){
        currentCharter = charter;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        LayoutInflater inflater = LayoutInflater.from(mContext);
        final ViewHolder viewHolder;
        if(convertView==null) {
            viewHolder= new ViewHolder();
            convertView = inflater.inflate(R.layout.cataloguelistview_item, parent, false);
            viewHolder.no = convertView.findViewById(R.id.tv_no);
            viewHolder.catalogue_tv = (TextView)convertView.findViewById(R.id.catalogue_tv);
            convertView.setTag(viewHolder);
        }else {
            viewHolder = (ViewHolder)convertView.getTag();
        }
        boolean current = currentCharter == position;
        int color = mContext.getResources().getColor(
                current ? R.color.colorAccent : R.color.text_primary);
        viewHolder.catalogue_tv.setTextColor(color);
        viewHolder.no.setTextColor(current ? color
                : mContext.getResources().getColor(R.color.text_secondary));
        int style = current ? Typeface.BOLD : Typeface.NORMAL;
        viewHolder.catalogue_tv.setTypeface(null, style);
        viewHolder.no.setTypeface(null, style);

        String name = bookCatalogueList.get(position).getBookCatalogue().replaceAll("^[\\s\u3000]+|[\\s\u3000]+$", "");
        Matcher m = CHAPTER.matcher(name);
        boolean split = m.matches();
        viewHolder.no.setVisibility(split ? View.VISIBLE : View.GONE);
        viewHolder.no.setText(split ? m.group(1) : "");
        viewHolder.catalogue_tv.setText(split ? m.group(2) : name);
        return convertView;
    }

    class ViewHolder {
        TextView no, catalogue_tv;
    }
}
