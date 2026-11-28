package io.github.iiddon.splitbill;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(SplitBillPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
