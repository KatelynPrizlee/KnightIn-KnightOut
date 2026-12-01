package com.example.knightinknightout.activities;

import com.example.knightinknightout.R;
import com.example.knightinknightout.models.Event;

public class KnightOutActivity
        extends EventDiscoveryActivity {

    @Override
    protected int getLayoutId() {

        return R.layout.activity_knight_out;
    }

    @Override
    protected String getEventType() {

        return Event.KNIGHT_OUT;
    }
}
