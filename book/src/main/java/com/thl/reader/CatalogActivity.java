package com.thl.reader;

import androidx.appcompat.widget.Toolbar;
import android.view.View;

import com.thl.reader.base.BaseActivity;
import com.thl.reader.fragment.CatalogFragment;
import com.thl.reader.util.FileUtils;
import com.thl.reader.util.PageFactory;

/** 目录页。 */
public class CatalogActivity extends BaseActivity {

    Toolbar toolbar;

    private PageFactory pageFactory;

    @Override
    public int getLayoutRes() {
        return R.layout.activity_catalog;
    }

    @Override
    protected void initData() {
        toolbar = (Toolbar) findViewById(R.id.toolbar);
        pageFactory = PageFactory.getInstance();

        setSupportActionBar(toolbar);
        //设置导航图标
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationIcon(R.drawable.bt_nav_back);
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(FileUtils.getFileName(pageFactory.getBookPath()));
        }

        getSupportFragmentManager().beginTransaction()
                .replace(R.id.container, CatalogFragment.newInstance(pageFactory.getBookPath()))
                .commit();
    }

    @Override
    protected void initListener() {

    }

}
