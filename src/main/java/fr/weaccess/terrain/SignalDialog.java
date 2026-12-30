package fr.weaccess.terrain;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import java.util.EnumMap;
import java.util.Locale;
import static fr.weaccess.terrain.SignalLevels.*;

/** Edit the three inclusive lower bounds together. A reset is provisional until Save. */
final class SignalDialog {
    private final MainActivity a;
    private final EnumMap<Metric,EditText[]> rows=new EnumMap<>(Metric.class);
    SignalDialog(MainActivity a){this.a=a;}

    void show(){
        ScrollView scroll=new ScrollView(a);
        LinearLayout form=a.col();
        form.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(12));
        scroll.addView(form);
        form.addView(a.txt("Saisissez le minimum inclus pour chaque couleur, du meilleur signal au plus faible.",14,MainActivity.FG,false));
        String[] names={"Vert","Jaune","Orange"};
        int[] colors={GREEN,YELLOW,ORANGE};
        for(Metric metric:Metric.values()){
            TextView title=a.txt(metric.name()+"  ·  "+metric.unit,15,MainActivity.FG,true);
            title.setPadding(0,a.dp(14),0,a.dp(4));
            form.addView(title);
            LinearLayout row=a.row();
            form.addView(row);
            EditText[] fields=new EditText[3];
            rows.put(metric,fields);
            for(int i=0;i<3;i++){
                LinearLayout col=a.col();
                var lp=a.flex();lp.setMargins(a.dp(2),0,a.dp(2),0);
                row.addView(col,lp);
                TextView label=a.txt(names[i],13,MainActivity.FG,true);
                label.setGravity(Gravity.CENTER);
                label.setBackground(a.bg(colors[i],6));
                label.setPadding(0,a.dp(3),0,a.dp(3));
                col.addView(label);
                EditText edit=a.input("","",false);
                edit.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_SIGNED);
                // Center the number within the visible column, not a scrollable text layout.
                edit.setHorizontallyScrolling(false);
                edit.setPadding(a.dp(4),0,a.dp(4),0);
                edit.setGravity(Gravity.CENTER);
                edit.setSelectAllOnFocus(true);
                edit.setContentDescription(metric.name()+" · "+names[i]+" · minimum en "+metric.unit);
                col.addView(edit,new LinearLayout.LayoutParams(-1,a.dp(48)));
                fields[i]=edit;
            }
        }
        fill(false);
        TextView note=a.txt("Rouge en dessous du seuil orange. Gris si la mesure est indisponible. La couverture RSRP compte le vert et le jaune. Les rapports terminés conservent leurs seuils.",13,MainActivity.DIM,false);
        note.setPadding(0,a.dp(12),0,0);
        form.addView(note);
        form.addView(a.button("Rétablir les valeurs par défaut",()->fill(true),MainActivity.SOFT));
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Niveaux de signal").setView(scroll)
            .setPositiveButton("Enregistrer",null).setNegativeButton("Annuler",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(save())dialog.dismiss();
        });
    }

    private void fill(boolean defaults){
        for(Metric m:Metric.values()){
            Scale s=defaults?m.defaults:a.levels.get(m);
            int[] values={s.green,s.yellow,s.orange};
            EditText[] fields=rows.get(m);
            for(int i=0;i<3;i++){
                fields[i].setError(null);
                fields[i].setText(String.format(Locale.FRANCE,"%d",values[i]));
            }
        }
    }
    private boolean error(EditText field,String message){
        field.requestFocus();
        field.setError(message);
        return false;
    }
    private boolean save(){
        var editor=a.prefs.edit();
        for(Metric m:Metric.values()){
            EditText[] fields=rows.get(m);
            int[] values=new int[3];
            for(int i=0;i<3;i++){
                try{values[i]=Integer.parseInt(a.str(fields[i]));}
                catch(NumberFormatException e){return error(fields[i],"Saisir un entier");}
                if(values[i]<=m.min||values[i]>m.max)
                    return error(fields[i],m.name()+" entre "+(m.min+1)+" et "+m.max+" "+m.unit);
                if(i>0&&values[i]>=values[i-1])return error(fields[i],"Respecter vert > jaune > orange");
            }
            SignalLevels.save(editor,m,new Scale(values[0],values[1],values[2]));
        }
        editor.apply();
        a.levels=new SignalLevels(a.prefs);
        // A later MOS import must regenerate the same map for a completed session.
        if(a.survey.running()||a.survey.file==null)a.survey.levels=a.levels;
        if(a.page==0||a.page==2)a.show(a.page);
        else a.refresh();
        return true;
    }
}
