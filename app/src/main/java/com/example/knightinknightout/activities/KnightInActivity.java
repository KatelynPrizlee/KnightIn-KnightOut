package com.example.knightinknightout.activities;

import com.example.knightinknightout.R;
import com.example.knightinknightout.models.Event;

public class KnightInActivity
        extends EventDiscoveryActivity {

    @Override
    protected int getLayoutId() {

        return R.layout.activity_knight_in;
    }

    @Override
    protected String getEventType() {

        return Event.KNIGHT_IN;
    }
}
