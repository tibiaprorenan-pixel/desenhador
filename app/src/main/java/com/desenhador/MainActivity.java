package com.desenhador;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import java.io.*;

public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setFitsSystemWindows(true);
        Button foto = new Button(this);
        foto.setText("1. Escolher foto");
        foto.setOnClickListener(v -> startActivityForResult(
            new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 1));
        Button perm = new Button(this);
        perm.setText("2. Ativar o Desenhador na acessibilidade");
        perm.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        TextView t = new TextView(this);
        t.setText("3. Abra o app de desenho. No painel flutuante, toque em Área, arraste um retângulo e toque em Desenhar. Deixe o painel fora da área.");
        t.setPadding(30, 30, 30, 30);
        l.addView(foto); l.addView(perm); l.addView(t);
        setContentView(l);
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData());
             OutputStream out = openFileOutput("foto", MODE_PRIVATE)) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            Toast.makeText(this, "Foto salva", Toast.LENGTH_SHORT).show();
        } catch (IOException e) {
            Toast.makeText(this, "Não consegui abrir a foto", Toast.LENGTH_LONG).show();
        }
    }
}
