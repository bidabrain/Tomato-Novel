package com.thl.reader;

import com.thl.reader.base.BaseActivity;
import com.thl.reader.fragment.CatalogFragment;
import com.thl.reader.util.FileUtils;
import com.thl.reader.util.PageFactory;

/** 目录页。 */
public class CatalogActivity extends BaseActivity {

    @Override
    public int getLayoutRes() {
        return R.layout.activity_catalog;
    }

    @Override
    protected void initData() {
        PageFactory pageFactory = PageFactory.getInstance();
        setPageTitle(FileUtils.getFileName(pageFactory.getBookPath()));

        getSupportFragmentManager().beginTransaction()
                .replace(R.id.container, CatalogFragment.newInstance(pageFactory.getBookPath()))
                .commit();
    }

    @Override
    protected void initListener() {

    }

}
