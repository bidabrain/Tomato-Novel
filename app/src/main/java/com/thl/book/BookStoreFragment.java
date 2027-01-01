package com.thl.book;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import com.thl.book.base.FixedHeaderAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.thl.book.network.BookStoreApi;
import com.thl.book.network.dto.RankBook;
import com.thl.book.network.dto.RankCategory;
import com.thl.reader.util.UiTheme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BookStoreFragment extends Fragment {

    private RecyclerView rvBooks;
    private SwipeRefreshLayout swipeRefresh;
    private View progressLoading;
    private View layoutError;
    private LinearLayout chipGroup;
    private FlowLayout expandCategories;
    private TextView moreChip;
    /** 频道切换行、分类行、分类横向滚动容器 */
    private View rowChannel, rowChips;
    private android.widget.HorizontalScrollView hsvChips;
    private TextView tvChannelFemale, tvChannelMale;

    private static final String CHANNEL_FEMALE = "female";
    private static final String CHANNEL_MALE = "male";
    private static final String PREF_STORE_CHANNEL = "store_channel";
    /** 当前频道；数据里没有频道信息时不区分频道 */
    private String currentChannel = CHANNEL_FEMALE;

    // Banner
    private View bannerContainer;
    private ViewPager2 vpBanner;
    private LinearLayout bannerDots;
    private View rowFeaturedHeader;
    private TextView tvRefreshBooks;
    private BannerAdapter bannerAdapter;
    private final List<RankBook> bannerBooks = new ArrayList<>();
    private final Handler autoScrollHandler = new Handler(Looper.getMainLooper());
    private Runnable autoScrollRunnable;
    private static final int AUTO_SCROLL_INTERVAL_MS = 3000;

    private BookGridAdapter gridAdapter;
    private List<RankCategory> categories;
    private int selectedIndex = 0;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    /** 头部（搜索 ~ 精选推荐标题），作为列表第一项随书籍滚动 */
    private View storeHeader;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_book_store, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        rvBooks = view.findViewById(R.id.rv_books);
        storeHeader = view.findViewById(R.id.store_header);
        swipeRefresh = view.findViewById(R.id.swipe_refresh);
        progressLoading = view.findViewById(R.id.progress_loading);
        layoutError = view.findViewById(R.id.layout_error);
        chipGroup = view.findViewById(R.id.chip_group);
        expandCategories = view.findViewById(R.id.expand_categories);
        rowChannel = view.findViewById(R.id.row_channel);
        rowChips = view.findViewById(R.id.row_chips);
        hsvChips = view.findViewById(R.id.hsv_chips);
        tvChannelFemale = view.findViewById(R.id.tv_channel_female);
        tvChannelMale = view.findViewById(R.id.tv_channel_male);
        moreChip = view.findViewById(R.id.tv_more_chip);
        moreChip.setOnClickListener(v -> toggleExpandCategories());
        tvChannelFemale.setOnClickListener(v -> switchChannel(CHANNEL_FEMALE));
        tvChannelMale.setOnClickListener(v -> switchChannel(CHANNEL_MALE));
        currentChannel = SharedPreferencesUtils.getString(requireContext(),
                PREF_STORE_CHANNEL, CHANNEL_FEMALE);
        int d = Math.round(getResources().getDisplayMetrics().density);
        expandCategories.setSpacing(8 * d, 8 * d);

        // Banner views
        bannerContainer = view.findViewById(R.id.banner_container);
        vpBanner = view.findViewById(R.id.vp_banner);
        bannerDots = view.findViewById(R.id.banner_dots);
        rowFeaturedHeader = view.findViewById(R.id.row_featured_header);
        tvRefreshBooks = view.findViewById(R.id.tv_refresh_books);

        view.findViewById(R.id.btn_retry).setOnClickListener(v -> fetchData());

        // Banner adapter setup
        bannerAdapter = new BannerAdapter(bannerBooks);
        vpBanner.setAdapter(bannerAdapter);
        vpBanner.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateDots(position);
            }
        });

        // Banner click: open book detail
        bannerAdapter.setOnItemClickListener(book -> {
            if (book != null) {
                BookDetailActivity.start(requireActivity(),
                        book.title, book.author, book.reads, book.intro, book.cover);
            }
        });

        // Auto-scroll runnable
        autoScrollRunnable = new Runnable() {
            @Override
            public void run() {
                if (!bannerBooks.isEmpty()) {
                    int next = (vpBanner.getCurrentItem() + 1) % bannerBooks.size();
                    vpBanner.setCurrentItem(next, !UiTheme.isEink(requireContext()));
                    autoScrollHandler.postDelayed(this, AUTO_SCROLL_INTERVAL_MS);
                }
            }
        };

        // Refresh books button
        if (tvRefreshBooks != null) {
            tvRefreshBooks.setOnClickListener(v -> {
                if (categories != null && !categories.isEmpty()) {
                    RankDataCache.randomizeCategory(categories.get(selectedIndex));
                    showBooksForIndex(selectedIndex);
                    updateBanner(categories);
                }
            });
        }

        rvBooks.setHasFixedSize(false);
        gridAdapter = new BookGridAdapter(book ->
                BookDetailActivity.start(requireActivity(),
                        book.title, book.author, book.reads, book.intro, book.cover));
        // 头部作为列表第一项，随书籍一起滚动（之后不能再用 view.findViewById 找头部里的控件）
        FixedHeaderAdapter.attach(rvBooks, storeHeader, gridAdapter, 4);

        // Left/right swipe to change category
        GestureDetector swipeDetector = new GestureDetector(requireContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    private static final int SWIPE_MIN_DISTANCE = 80;
                    private static final int SWIPE_MIN_VELOCITY = 200;

                    @Override
                    public boolean onFling(MotionEvent e1, MotionEvent e2,
                                          float velocityX, float velocityY) {
                        if (e1 == null || e2 == null || categories == null || categories.isEmpty())
                            return false;
                        float diffX = e2.getX() - e1.getX();
                        float diffY = e2.getY() - e1.getY();
                        if (Math.abs(diffX) > Math.abs(diffY)
                                && Math.abs(diffX) > SWIPE_MIN_DISTANCE
                                && Math.abs(velocityX) > SWIPE_MIN_VELOCITY) {
                            // 只在当前频道的分类之间循环切换
                            List<Integer> ids = channelIndices();
                            if (ids.isEmpty()) return false;
                            int pos = Math.max(0, ids.indexOf(selectedIndex));
                            int next = diffX < 0
                                    ? (pos + 1) % ids.size()
                                    : (pos - 1 + ids.size()) % ids.size();
                            selectCategory(ids.get(next));
                            return true;
                        }
                        return false;
                    }
                });
        rvBooks.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            /** 本次手势是否从头部开始（头部有横向滑动的轮播图，不能触发切换分类） */
            private boolean startedOnHeader;

            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    startedOnHeader = rv.findChildViewUnder(e.getX(), e.getY()) == storeHeader;
                }
                if (!startedOnHeader) swipeDetector.onTouchEvent(e);
                return false;
            }
        });

        swipeRefresh.setColorSchemeResources(R.color.colorPrimary);
        swipeRefresh.setOnRefreshListener(() -> {
            if (categories != null) {
                for (RankCategory cat : categories) {
                    RankDataCache.randomizeCategory(cat);
                }
                showBooksForIndex(selectedIndex);
                updateBanner(categories);
                swipeRefresh.setRefreshing(false);
            } else {
                fetchData();
            }
        });

        // Store search bar
        EditText etStoreSearch = storeHeader.findViewById(R.id.et_store_search);
        etStoreSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String query = etStoreSearch.getText().toString().trim();
                if (!TextUtils.isEmpty(query)) {
                    Intent intent = new Intent(requireContext(), SearchResultActivity.class);
                    intent.putExtra(SearchResultActivity.EXTRA_QUERY, query);
                    startActivity(intent);
                }
                return true;
            }
            return false;
        });

        if (RankDataCache.hasData()) {
            showCategories(RankDataCache.getCategories());
            refreshInBackground();
        } else {
            fetchData();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!bannerBooks.isEmpty()) {
            autoScrollHandler.postDelayed(autoScrollRunnable, AUTO_SCROLL_INTERVAL_MS);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        autoScrollHandler.removeCallbacks(autoScrollRunnable);
    }

    private void fetchData() {
        showLoading();
        final String url = ServerConfig.getStoreUrl(requireContext());
        executor.execute(() -> {
            List<RankCategory> result = BookStoreApi.fetchRankData(url);
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                if (result != null && !result.isEmpty()) {
                    RankDataCache.setCategories(result);
                    showCategories(RankDataCache.getCategories());
                } else {
                    showError();
                }
            });
        });
    }

    private void refreshInBackground() {
        final String url = ServerConfig.getStoreUrl(requireContext());
        executor.execute(() -> {
            List<RankCategory> result = BookStoreApi.fetchRankData(url);
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                if (result != null && !result.isEmpty()) {
                    RankDataCache.setCategories(result);
                    categories = RankDataCache.getCategories();
                    buildChips();
                    showBooksForIndex(selectedIndex);
                    updateBanner(categories);
                }
            });
        });
    }

    private void showCategories(List<RankCategory> cats) {
        if (getView() == null) return;
        this.categories = cats;
        // 默认选中当前频道（上次选的频道）的第一个分类
        List<Integer> ids = channelIndices();
        this.selectedIndex = ids.isEmpty() ? 0 : ids.get(0);

        progressLoading.setVisibility(View.GONE);
        layoutError.setVisibility(View.GONE);
        swipeRefresh.setVisibility(View.VISIBLE);
        rowChips.setVisibility(View.VISIBLE);

        if (bannerContainer != null) bannerContainer.setVisibility(View.VISIBLE);
        if (rowFeaturedHeader != null) rowFeaturedHeader.setVisibility(View.VISIBLE);

        buildChips();
        showBooksForIndex(selectedIndex);
        updateBanner(cats);

        // Start auto-scroll
        autoScrollHandler.removeCallbacks(autoScrollRunnable);
        autoScrollHandler.postDelayed(autoScrollRunnable, AUTO_SCROLL_INTERVAL_MS);
    }

    private void updateBanner(List<RankCategory> cats) {
        if (vpBanner == null || bannerDots == null) return;
        List<RankBook> pool = new ArrayList<>();
        // 轮播只推荐当前频道的书
        boolean byChannel = hasChannels();
        for (RankCategory cat : cats) {
            if (byChannel && !currentChannel.equals(cat.channel)) continue;
            if (cat.displayBooks != null) pool.addAll(cat.displayBooks);
        }
        Collections.shuffle(pool);
        bannerBooks.clear();
        for (int i = 0; i < Math.min(3, pool.size()); i++) bannerBooks.add(pool.get(i));
        bannerAdapter.notifyDataSetChanged();
        updateDots(0);
    }

    private void updateDots(int selectedPosition) {
        if (bannerDots == null) return;
        bannerDots.removeAllViews();
        int size = bannerBooks.size();
        int dotSize = dp(requireContext(), 6);
        int dotMargin = dp(requireContext(), 3);
        for (int i = 0; i < size; i++) {
            View dot = new View(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dotSize, dotSize);
            lp.setMargins(dotMargin, 0, dotMargin, 0);
            dot.setLayoutParams(lp);
            android.graphics.drawable.GradientDrawable dotDrawable = new android.graphics.drawable.GradientDrawable();
            dotDrawable.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            dotDrawable.setColor(getResources().getColor(
                    i == selectedPosition ? R.color.colorAccent : R.color.bg_card));
            dotDrawable.setStroke(1, getResources().getColor(
                    i == selectedPosition ? R.color.colorAccent : R.color.divider_color));
            dot.setBackground(dotDrawable);
            bannerDots.addView(dot);
        }
    }

    /** 数据里是否带频道信息（没有时不显示频道切换，所有分类放在一起） */
    private boolean hasChannels() {
        if (categories == null) return false;
        for (RankCategory c : categories) {
            if (c.channel != null && !c.channel.isEmpty()) return true;
        }
        return false;
    }

    /** 当前频道下的分类在 categories 中的下标 */
    private List<Integer> channelIndices() {
        List<Integer> ids = new ArrayList<>();
        if (categories == null) return ids;
        boolean byChannel = hasChannels();
        for (int i = 0; i < categories.size(); i++) {
            if (!byChannel || currentChannel.equals(categories.get(i).channel)) ids.add(i);
        }
        // 当前频道没有任何分类（例如数据变化）时退回显示全部
        if (ids.isEmpty()) {
            for (int i = 0; i < categories.size(); i++) ids.add(i);
        }
        return ids;
    }

    private void switchChannel(String channel) {
        if (categories == null || channel.equals(currentChannel)) return;
        currentChannel = channel;
        SharedPreferencesUtils.saveString(requireContext(), PREF_STORE_CHANNEL, channel);
        List<Integer> ids = channelIndices();
        selectedIndex = ids.isEmpty() ? 0 : ids.get(0);
        expandCategories.setVisibility(View.GONE);
        buildChips();
        showBooksForIndex(selectedIndex);
        updateBanner(categories);
        hsvChips.scrollTo(0, 0);
    }

    private TextView newChip(Context ctx, int index) {
        int padH = dp(ctx, 12);
        TextView chip = new TextView(ctx);
        chip.setText(categories.get(index).name);
        chip.setTextSize(13);
        chip.setSingleLine(true);
        chip.setGravity(android.view.Gravity.CENTER);
        chip.setMinHeight(dp(ctx, 34));
        chip.setPadding(padH, 0, padH, 0);
        applyChipStyle(chip, index == selectedIndex);
        return chip;
    }

    private void buildChips() {
        if (getContext() == null || categories == null) return;
        Context ctx = requireContext();
        chipGroup.removeAllViews();
        expandCategories.removeAllViews();

        // 频道切换
        boolean byChannel = hasChannels();
        rowChannel.setVisibility(byChannel ? View.VISIBLE : View.GONE);
        if (byChannel) {
            applyChannelStyle(tvChannelFemale, CHANNEL_FEMALE.equals(currentChannel));
            applyChannelStyle(tvChannelMale, CHANNEL_MALE.equals(currentChannel));
        }

        // 分类行：横向滑动，按字数占宽
        List<Integer> ids = channelIndices();
        TextView selectedChip = null;
        for (int index : ids) {
            TextView chip = newChip(ctx, index);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(ctx, 8), 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> selectCategory(index));
            chipGroup.addView(chip);
            if (index == selectedIndex) selectedChip = chip;
        }
        // 选中的分类滚到可见位置（两侧多留出渐隐区的宽度）
        if (selectedChip != null) {
            final TextView target = selectedChip;
            hsvChips.post(() -> {
                int left = target.getLeft() - dp(ctx, 32);
                int right = target.getRight() + dp(ctx, 32) - hsvChips.getWidth();
                int x = hsvChips.getScrollX();
                if (left < x) hsvChips.smoothScrollTo(left, 0);
                else if (right > x) hsvChips.smoothScrollTo(right, 0);
            });
        }

        // 展开面板：当前频道全部分类，流式排列自动换行
        for (int index : ids) {
            TextView chip = newChip(ctx, index);
            chip.setOnClickListener(v -> {
                selectCategory(index);
                collapsePanel();
            });
            expandCategories.addView(chip);
        }
        updateMoreChipText();
    }

    /** 频道切换：颜色和下划线由选中状态决定 */
    private void applyChannelStyle(TextView tv, boolean selected) {
        tv.setSelected(selected);
        tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void updateMoreChipText() {
        if (moreChip == null) return;
        boolean expanded = expandCategories != null
                && expandCategories.getVisibility() == View.VISIBLE;
        moreChip.setText(expanded ? "收起" : "更多");
        moreChip.setCompoundDrawablesWithIntrinsicBounds(0, 0,
                expanded ? R.drawable.ic_expand_less : R.drawable.ic_expand_more, 0);
    }

    private void toggleExpandCategories() {
        if (expandCategories.getVisibility() == View.VISIBLE) {
            collapsePanel();
        } else {
            expandPanel();
        }
    }

    private void expandPanel() {
        expandCategories.setVisibility(View.VISIBLE);
        expandCategories.measure(
                View.MeasureSpec.makeMeasureSpec(((View) expandCategories.getParent()).getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int targetHeight = expandCategories.getMeasuredHeight();
        ViewGroup.LayoutParams lp = expandCategories.getLayoutParams();
        lp.height = 0;
        expandCategories.requestLayout();

        ValueAnimator anim = ValueAnimator.ofInt(0, targetHeight);
        anim.setDuration(UiTheme.isEink(requireContext()) ? 0 : 220);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(va -> {
            lp.height = (int) va.getAnimatedValue();
            expandCategories.requestLayout();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                expandCategories.requestLayout();
            }
        });
        anim.start();
        updateMoreChipText();
    }

    private void collapsePanel() {
        int startHeight = expandCategories.getHeight();
        ViewGroup.LayoutParams lp = expandCategories.getLayoutParams();

        ValueAnimator anim = ValueAnimator.ofInt(startHeight, 0);
        anim.setDuration(UiTheme.isEink(requireContext()) ? 0 : 180);
        anim.setInterpolator(new AccelerateInterpolator());
        anim.addUpdateListener(va -> {
            lp.height = (int) va.getAnimatedValue();
            expandCategories.requestLayout();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                expandCategories.setVisibility(View.GONE);
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                updateMoreChipText();
            }
        });
        anim.start();
    }

    private void applyChipStyle(TextView chip, boolean selected) {
        chip.setBackgroundResource(selected ? R.drawable.bg_pill_solid : R.drawable.bg_pill_soft);
        chip.setTextColor(getResources().getColor(selected ? R.color.on_primary : R.color.colorAccent));
        chip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void selectCategory(int index) {
        if (categories == null || categories.isEmpty() || index == selectedIndex) return;
        selectedIndex = index;
        buildChips();
        showBooksForIndex(index);
    }

    private void showBooksForIndex(int index) {
        if (categories == null || index >= categories.size()) return;
        gridAdapter.setBooks(categories.get(index).displayBooks);
        // 第 0 项是头部：头部还在屏幕上时不动；否则对齐到第一本书（位于顶栏下方）
        GridLayoutManager glm = (GridLayoutManager) rvBooks.getLayoutManager();
        if (glm != null && glm.findFirstVisibleItemPosition() > 0) {
            glm.scrollToPositionWithOffset(1, 0);
        }
    }

    private void showLoading() {
        if (getView() == null) return;
        progressLoading.setVisibility(View.VISIBLE);
        layoutError.setVisibility(View.GONE);
        rowChips.setVisibility(View.GONE);
        rowChannel.setVisibility(View.GONE);
        expandCategories.setVisibility(View.GONE);
        if (bannerContainer != null) bannerContainer.setVisibility(View.GONE);
        if (rowFeaturedHeader != null) rowFeaturedHeader.setVisibility(View.GONE);
    }

    private void showError() {
        if (getView() == null) return;
        progressLoading.setVisibility(View.GONE);
        layoutError.setVisibility(View.VISIBLE);
        rowChips.setVisibility(View.GONE);
        rowChannel.setVisibility(View.GONE);
        expandCategories.setVisibility(View.GONE);
        if (bannerContainer != null) bannerContainer.setVisibility(View.GONE);
        if (rowFeaturedHeader != null) rowFeaturedHeader.setVisibility(View.GONE);
    }

    private static int dp(Context ctx, int dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    // ── Banner Adapter ────────────────────────────────────────────────────────

    static class BannerAdapter extends RecyclerView.Adapter<BannerAdapter.VH> {

        interface OnItemClickListener { void onClick(RankBook book); }

        private final List<RankBook> books;
        private OnItemClickListener listener;

        BannerAdapter(List<RankBook> books) {
            this.books = books;
        }

        void setOnItemClickListener(OnItemClickListener l) {
            this.listener = l;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_store_banner, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            RankBook book = books.get(position);
            holder.tvTitle.setText(book.title);
            holder.tvAuthor.setText(book.author != null ? book.author : "");

            if (book.cover != null && !book.cover.isEmpty()) {
                Glide.with(holder.ivCover.getContext())
                        .load(book.cover)
                        .placeholder(R.mipmap.cover_default_new)
                        .error(R.mipmap.cover_default_new)
                        .into(holder.ivCover);
            } else {
                holder.ivCover.setImageResource(R.mipmap.cover_default_new);
            }

            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onClick(book);
            });
        }

        @Override
        public int getItemCount() { return books.size(); }

        static class VH extends RecyclerView.ViewHolder {
            final ImageView ivCover;
            final TextView tvTitle, tvAuthor;
            VH(View v) {
                super(v);
                ivCover = v.findViewById(R.id.iv_cover);
                tvTitle = v.findViewById(R.id.tv_title);
                tvAuthor = v.findViewById(R.id.tv_author);
            }
        }
    }

    // ── 网格 Adapter ─────────────────────────────────────────────────────────

    static class BookGridAdapter extends RecyclerView.Adapter<BookGridAdapter.VH> {

        interface OnBookClickListener { void onBookClick(RankBook book); }

        private List<RankBook> books;
        private final OnBookClickListener listener;

        BookGridAdapter(OnBookClickListener listener) {
            this.listener = listener;
        }

        void setBooks(List<RankBook> books) {
            this.books = books;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_book_grid, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            RankBook book = books.get(position);
            holder.tvTitle.setText(book.title);
            if (holder.tvAuthor != null) {
                holder.tvAuthor.setText(book.author != null ? book.author : "");
            }
            if (holder.tvReads != null) {
                holder.tvReads.setText(formatReads(book.reads));
            }
            if (book.cover != null && !book.cover.isEmpty()) {
                Glide.with(holder.ivCover.getContext())
                        .load(book.cover)
                        .placeholder(R.mipmap.cover_default_new)
                        .error(R.mipmap.cover_default_new)
                        .into(holder.ivCover);
            } else {
                Glide.with(holder.ivCover.getContext()).clear(holder.ivCover);
                holder.ivCover.setImageResource(R.mipmap.cover_default_new);
            }
            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onBookClick(book);
            });
        }

        private String formatReads(String reads) {
            if (reads == null || reads.isEmpty()) return "";
            try {
                long num = Long.parseLong(reads.replaceAll("[^0-9]", ""));
                if (num >= 10000) {
                    double wan = num / 10000.0;
                    return String.format("%.1f万好评", wan);
                }
                return reads;
            } catch (NumberFormatException e) {
                return reads;
            }
        }

        @Override
        public int getItemCount() { return books == null ? 0 : books.size(); }

        static class VH extends RecyclerView.ViewHolder {
            final ImageView ivCover;
            final TextView tvTitle, tvAuthor, tvReads;
            VH(View v) {
                super(v);
                ivCover = v.findViewById(R.id.iv_cover);
                tvTitle = v.findViewById(R.id.tv_title);
                tvAuthor = v.findViewById(R.id.tv_author);
                tvReads = v.findViewById(R.id.tv_reads);
            }
        }
    }
}
