package com.vavin.vl53live;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.widget.*;
import java.util.Locale;

final class CalibrationSettings {
    private static final String STORE="tof_extrinsics";
    private static final String[] KEYS={"x","y","z","rx","ry","rz"};
    private static final String[] LABELS={
        "X, mm (+ right)","Y, mm (+ up)","Z, mm (+ toward screen)",
        "ToF rotation around X, °","ToF rotation around Y, °","ToF rotation around Z, °"
    };
    static float[] load(Context c) {
        SharedPreferences p=c.getSharedPreferences(STORE,Context.MODE_PRIVATE);
        float[] values=SensorExtrinsics.S25.clone();
        for(int i=0;i<values.length;i++) {
            float v=p.getFloat(KEYS[i],values[i]);
            if(Float.isFinite(v)&&Math.abs(v)<=(i<3?100:45)) values[i]=v;
        }
        return values;
    }
    private static void save(Context c,float[] values) {
        SharedPreferences.Editor e=c.getSharedPreferences(STORE,Context.MODE_PRIVATE).edit();
        for(int i=0;i<values.length;i++) e.putFloat(KEYS[i],values[i]);
        e.apply();
    }
    static void show(Activity a) {
        LinearLayout form=new LinearLayout(a);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.round(20*a.getResources().getDisplayMetrics().density);
        form.setPadding(pad,pad/2,pad,pad/2);
        TextView hint=new TextView(a);
        hint.setText("Position of the main RGB camera relative to the ToF center. Face the phone screen with the top of the phone pointing up. X points right, Y up, and Z toward the screen. On the S25 Ultra, the camera is to the right of and below the ToF sensor. The angles define the rotation from the ToF coordinate system to the RGB camera coordinate system.");
        form.addView(hint);
        EditText[] fields=new EditText[6];
        float[] values=load(a);
        for(int i=0;i<fields.length;i++) {
            TextView label=new TextView(a);label.setText(LABELS[i]);form.addView(label);
            EditText field=new EditText(a);
            field.setSingleLine(true);
            field.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);
            field.setText(String.format(Locale.US,"%.2f",values[i]));
            fields[i]=field;form.addView(field);
        }
        ScrollView scroll=new ScrollView(a);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Camera-to-sensor offset")
            .setView(scroll).setNegativeButton("Cancel",null)
            .setNeutralButton("S25 Ultra",null).setPositiveButton("Save",null).create();
        dialog.setOnShowListener(v->{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(w->{
                for(int i=0;i<fields.length;i++) fields[i].setText(String.format(Locale.US,"%.2f",SensorExtrinsics.S25[i]));
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{
                float[] entered=new float[6];
                for(int i=0;i<fields.length;i++) {
                    try {
                        entered[i]=Float.parseFloat(fields[i].getText().toString().trim().replace(',','.'));
                        if(!Float.isFinite(entered[i])||Math.abs(entered[i])>(i<3?100:45)) throw new NumberFormatException();
                    } catch(NumberFormatException e) {
                        fields[i].setError(i<3?"Enter a value from -100 to +100 mm":"Enter a value from -45 to +45°");return;
                    }
                }
                save(a,entered);dialog.dismiss();
            });
        });
        dialog.show();
    }
}
