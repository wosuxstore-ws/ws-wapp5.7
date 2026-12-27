package com.wl.orders;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.res.ResourcesCompat;
import com.android.volley.toolbox.ImageLoader;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One shop bill: number, customer, the products and their amounts. */
public class StoreSaleActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_store_sale);
        findViewById(R.id.backButton).setOnClickListener(v -> finish());
        findViewById(R.id.moreButton).setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(this, v);
            menu.getMenu().add("Refresh");
            menu.setOnMenuItemClickListener(item -> {
                load();
                return true;
            });
            menu.show();
        });
        load();
    }

    private void load() {
        View progress = findViewById(R.id.detailProgressBar);
        progress.setVisibility(View.VISIBLE);
        new QrManager(this, new SessionManager(this).getToken())
                .storeSale(getIntent().getIntExtra("sale_id", 0), new ApiCallback() {
                    @Override
                    public void onSuccess(JSONObject response) {
                        progress.setVisibility(View.GONE);
                        JSONObject sale = response.optJSONObject("sale");
                        if (sale == null) {
                            toast(response.optString("message", "Sale not found"));
                            finish();
                            return;
                        }
                        show(sale);
                    }

                    @Override
                    public void onError(String message) {
                        progress.setVisibility(View.GONE);
                        toast(message);
                    }
                });
    }

    private void show(JSONObject sale) {
        JSONArray items = sale.optJSONArray("items");
        int count = 0;
        LinearLayout list = findViewById(R.id.itemsContainer);
        list.removeAllViews();
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            boolean cable = item.has("unit");
            count += cable ? 1 : item.optInt("qty");
            View row = getLayoutInflater().inflate(R.layout.item_store_line, list, false);
            ((TextView) row.findViewById(R.id.storeName)).setText(item.optString("name"));
            ((TextView) row.findViewById(R.id.storeQty)).setText(cable
                    ? "Length " + CableUnits.text(item.optDouble("qty")) + " " + item.optString("unit")
                    : "Qty " + item.optInt("qty"));
            double amount = item.optDouble("amount");
            ((TextView) row.findViewById(R.id.storeAmount)).setText(
                    amount < 0 ? "\u2014" : Format.moneyFixed(String.valueOf(amount)));
            ImageView image = row.findViewById(R.id.storeImage);
            String url = QrExistsSheet.imageUrl(Format.str(item, "img"));
            if (url.isEmpty()) {
                image.setImageResource(R.drawable.ic_box);
            } else {
                VolleySingleton.getInstance(getApplicationContext()).getImageLoader().get(url,
                        ImageLoader.getImageListener(image, R.drawable.ic_box, R.drawable.ic_box), 200, 200);
            }
            list.addView(row);
        }

        ((TextView) findViewById(R.id.heroNumber)).setText(sale.optString("code"));
        findViewById(R.id.heroStatus).setVisibility(View.GONE);
        findViewById(R.id.heroName).setVisibility(View.GONE);
        findViewById(R.id.heroEmail).setVisibility(View.GONE);
        ((TextView) findViewById(R.id.heroMeta)).setText((count == 1 ? "1 item" : count + " items") + "\n"
                + new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.US)
                .format(new Date(sale.optLong("sold_at") * 1000L)));
        ((TextView) findViewById(R.id.heroMeta)).setMaxLines(2);
        ((TextView) findViewById(R.id.heroTotal)).setText(Format.moneyFixed(sale.optString("total")));

        String name = sale.optString("name");
        String phone = sale.optString("phone");
        ((TextView) findViewById(R.id.detailName)).setText(name.isEmpty() ? "Walk-in customer" : name);
        ((TextView) findViewById(R.id.detailPhone)).setText(phone.isEmpty() ? "No number" : phone);

        LinearLayout totals = findViewById(R.id.totalsContainer);
        totals.removeAllViews();
        total(totals, "Total", Format.moneyFixed(sale.optString("total")), true);
        if (!sale.optString("payment").isEmpty()) total(totals, "Payment", sale.optString("payment"), false);
        findViewById(R.id.detailScroll).setVisibility(View.VISIBLE);
    }

    private void total(LinearLayout into, String label, String value, boolean bold) {
        View row = getLayoutInflater().inflate(R.layout.item_total_row, into, false);
        TextView l = row.findViewById(R.id.totalLabel);
        TextView v = row.findViewById(R.id.totalValue);
        l.setText(label);
        v.setText(value);
        if (bold) {
            l.setTypeface(ResourcesCompat.getFont(this, R.font.poppins_bold));
            v.setTypeface(ResourcesCompat.getFont(this, R.font.poppins_bold));
            l.setTextColor(getColor(R.color.home_title));
        }
        into.addView(row);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
