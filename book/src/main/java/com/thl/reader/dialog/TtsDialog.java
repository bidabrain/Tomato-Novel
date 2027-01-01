package com.thl.reader.dialog;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.thl.reader.util.DisplayUtils;

public class TtsDialog extends Dialog implements View.OnClickListener {

    private TextView tv_tts_play;
    private TextView tv_tts_prev;
    private TextView tv_tts_next;
    private TextView tv_speed_075;
    private TextView tv_speed_100;
    private TextView tv_speed_150;
    private TextView tv_speed_200;
    private TextView tv_engine_system;
    private TextView tv_engine_edge;

    private TtsListener mListener;
    private float currentSpeed = 1.0f;
    private boolean playing, edge;

    public interface TtsListener {
        void onPlay();
        void onPause();
        void onPrevChapter();
        void onNextChapter();
        void onSpeedChange(float speed);
        void onEngineSwitch(boolean useEdge);
    }

    public TtsDialog(Context context) {
        super(context, com.thl.reader.R.style.setting_dialog);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(com.thl.reader.R.layout.dialog_tts);

        tv_tts_play      = findViewById(com.thl.reader.R.id.tv_tts_play);
        tv_tts_prev      = findViewById(com.thl.reader.R.id.tv_tts_prev);
        tv_tts_next      = findViewById(com.thl.reader.R.id.tv_tts_next);
        tv_speed_075     = findViewById(com.thl.reader.R.id.tv_speed_075);
        tv_speed_100     = findViewById(com.thl.reader.R.id.tv_speed_100);
        tv_speed_150     = findViewById(com.thl.reader.R.id.tv_speed_150);
        tv_speed_200     = findViewById(com.thl.reader.R.id.tv_speed_200);
        tv_engine_system = findViewById(com.thl.reader.R.id.tv_engine_system);
        tv_engine_edge   = findViewById(com.thl.reader.R.id.tv_engine_edge);

        tv_tts_play.setOnClickListener(this);
        tv_tts_prev.setOnClickListener(this);
        tv_tts_next.setOnClickListener(this);
        tv_speed_075.setOnClickListener(this);
        tv_speed_100.setOnClickListener(this);
        tv_speed_150.setOnClickListener(this);
        tv_speed_200.setOnClickListener(this);
        tv_engine_system.setOnClickListener(this);
        tv_engine_edge.setOnClickListener(this);

        SheetStyle.bottom(this);

        selectSpeed(currentSpeed);
        selectEngine(edge);
        showPlayState();
    }

    @Override
    public void onClick(View v) {
        int id = v.getId();
        if (id == com.thl.reader.R.id.tv_tts_play) {
            if (mListener != null) {
                if (playing) mListener.onPause();
                else mListener.onPlay();
            }
        } else if (id == com.thl.reader.R.id.tv_tts_prev) {
            if (mListener != null) mListener.onPrevChapter();
        } else if (id == com.thl.reader.R.id.tv_tts_next) {
            if (mListener != null) mListener.onNextChapter();
        } else if (id == com.thl.reader.R.id.tv_speed_075) {
            changeSpeed(0.75f);
        } else if (id == com.thl.reader.R.id.tv_speed_100) {
            changeSpeed(1.0f);
        } else if (id == com.thl.reader.R.id.tv_speed_150) {
            changeSpeed(1.5f);
        } else if (id == com.thl.reader.R.id.tv_speed_200) {
            changeSpeed(2.0f);
        } else if (id == com.thl.reader.R.id.tv_engine_system) {
            selectEngine(false);
            if (mListener != null) mListener.onEngineSwitch(false);
        } else if (id == com.thl.reader.R.id.tv_engine_edge) {
            selectEngine(true);
            if (mListener != null) mListener.onEngineSwitch(true);
        }
    }

    private void changeSpeed(float speed) {
        currentSpeed = speed;
        selectSpeed(speed);
        if (mListener != null) mListener.onSpeedChange(speed);
    }

    public void setPlayState(boolean isPlaying) {
        playing = isPlaying;
        showPlayState();
    }

    private void showPlayState() {
        if (tv_tts_play == null) return; // 面板还没打开过，打开时再显示
        tv_tts_play.setText(playing ? "❚❚ 暂停" : "▶\uFE0E 播放");
        SheetStyle.select(tv_tts_play, true);
    }

    /** 同步高亮当前引擎按钮，由外部在 onEngineChanged 回调中调用 */
    public void setEngine(boolean isEdge) {
        selectEngine(isEdge);
    }

    /** 换一套颜色重建面板时，接着用原来的状态。 */
    public void copyState(TtsDialog old) {
        currentSpeed = old.currentSpeed;
        playing = old.playing;
        edge = old.edge;
    }

    private void selectEngine(boolean isEdge) {
        edge = isEdge;
        if (tv_engine_system == null || tv_engine_edge == null) return;
        SheetStyle.select(tv_engine_system, !isEdge);
        SheetStyle.select(tv_engine_edge, isEdge);
    }

    private void selectSpeed(float speed) {
        SheetStyle.select(tv_speed_075, speed == 0.75f);
        SheetStyle.select(tv_speed_100, speed == 1.0f);
        SheetStyle.select(tv_speed_150, speed == 1.5f);
        SheetStyle.select(tv_speed_200, speed == 2.0f);
    }

    public void setTtsListener(TtsListener listener) {
        mListener = listener;
    }
}
