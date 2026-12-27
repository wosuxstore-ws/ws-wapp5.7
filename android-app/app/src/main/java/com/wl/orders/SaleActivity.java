package com.wl.orders;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Locale;

public class SaleActivity extends AppCompatActivity {
    private JSONArray items;
    private LinearLayout list;
    private TextView total;
    private android.view.View save;
    private JSONObject stock;   // product id -> pieces in stock, null until loaded

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_sale);
        EditText name = findViewById(R.id.saleName);
        EditText phone = findViewById(R.id.salePhone);
        list = findViewById(R.id.saleList);
        total = findViewById(R.id.saleTotal);
        save = findViewById(R.id.saleBar);
        findViewById(R.id.saleBack).setOnClickListener(v -> finish());
        save.setOnClickListener(v -> showBill(name.getText().toString().trim(), phone.getText().toString().trim()));
        items = Cart.load(this);
        render();
        loadStock();
    }

    private void loadStock() {
        StringBuilder ids = new StringBuilder();
        for (int i = 0; i < items.length(); i++) {
            ids.append(i == 0 ? "" : ",").append(items.optJSONObject(i).optInt("product_id"));
        }
        if (ids.length() == 0) return;
        new QrManager(this, new SessionManager(this).getToken()).stockCount(ids.toString(), new ApiCallback() {
            @Override
            public void onSuccess(JSONObject response) {
                stock = response.optJSONObject("stock");
                if (stock == null) toast(response.optString("message", "Couldn't load stock"));
                render();
            }

            @Override
            public void onError(String message) {
                toast("Couldn't load stock: " + message);
            }
        });
    }

    private int limit(JSONObject line) {
        return stock == null ? Integer.MAX_VALUE : stock.optInt(String.valueOf(line.optInt("product_id")));
    }

    private void warn(TextView text, JSONObject line, boolean show) {
        text.setText("Limit is " + limit(line) + " (in stock)");
        text.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    private void render() {
        list.removeAllViews();
        for (int i = 0; i < items.length(); i++) {
            final int index = i;
            JSONObject line = items.optJSONObject(i);
            android.view.View row = getLayoutInflater().inflate(R.layout.item_sale_line, list, false);
            ((TextView) row.findViewById(R.id.lineName)).setText(line.optString("name"));
            loadPhoto(row.findViewById(R.id.lineImage), line.optString("img"));
            EditText price = row.findViewById(R.id.linePrice);
            price.setText(line.optString("price"));
            if (!line.optBoolean("cable")) {
                price.addTextChangedListener(after(value -> put(line, "price", value)));
            }
            TextView qty = row.findViewById(R.id.lineQty);
            qty.setText(String.valueOf(line.optInt("qty")));
            TextView over = row.findViewById(R.id.lineWarn);
            if (line.optBoolean("cable")) {
                bindCable(row, line, price, over);
            } else {
                warn(over, line, line.optInt("qty") > limit(line));
                row.findViewById(R.id.lineMinus).setOnClickListener(v -> step(line, qty, over, -1));
                row.findViewById(R.id.linePlus).setOnClickListener(v -> step(line, qty, over, 1));
            }
            row.findViewById(R.id.lineRemove).setOnClickListener(v -> {
                items.remove(index);
                Cart.save(this, items);
                render();
            });
            list.addView(row);
        }
        showTotal();
    }

    /** A cable line: pick the unit, type or step the length. The price is for 1 of the chosen unit. */
    private void bindCable(android.view.View row, JSONObject line, EditText price, TextView note) {
        EditText length = row.findViewById(R.id.lineLength);
        Spinner units = row.findViewById(R.id.lineUnit);
        row.findViewById(R.id.lineQty).setVisibility(android.view.View.GONE);
        row.findViewById(R.id.lineUnitRow).setVisibility(android.view.View.VISIBLE);
        length.setVisibility(android.view.View.VISIBLE);
        ((TextView) row.findViewById(R.id.lineQtyLabel)).setText("Length:");
        length.setText(CableUnits.text(line.optDouble("qty")));

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, CableUnits.NAMES);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        units.setAdapter(adapter);
        units.setSelection(adapter.getPosition(line.optString("unit")));
        cableNote(note, line);

        price.addTextChangedListener(after(value -> {
            // remember the rate per meter, so changing the unit keeps the same rate
            double typed = number(value);
            if (!value.equals(line.optString("price"))) {
                try {
                    line.put("meter_price", typed / CableUnits.meters(line.optString("unit")));
                } catch (JSONException ignored) { }
                put(line, "price", value);
            }
        }));
        length.addTextChangedListener(after(value -> {
            put(line, "qty", number(value));
            cableNote(note, line);
        }));
        units.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                String unit = CableUnits.NAMES[position];
                if (unit.equals(line.optString("unit"))) return;
                put(line, "unit", unit);
                double rate = line.optDouble("meter_price", 0) * CableUnits.meters(unit);
                String text = rate > 0 ? CableUnits.text(rate) : "";
                put(line, "price", text);   // saved first, so the watcher sees no typing
                price.setText(text);
                cableNote(note, line);
            }

            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        row.findViewById(R.id.lineMinus).setOnClickListener(v -> {
            double less = line.optDouble("qty") - 1;
            if (less > 0) length.setText(CableUnits.text(less));
        });
        row.findViewById(R.id.linePlus).setOnClickListener(v ->
                length.setText(CableUnits.text(Math.min(line.optDouble("qty") + 1, Math.max(available(line), 0.01)))));
    }

    /** Length left on the roll, in the unit chosen for this sale (rounded down). */
    private double available(JSONObject line) {
        double left = CableUnits.convert(line.optDouble("stock_length"), line.optString("stock_unit"),
                line.optString("unit"));
        return Math.floor(left * 100 + 0.000001) / 100;
    }

    private void cableNote(TextView note, JSONObject line) {
        boolean tooMuch = line.optDouble("qty") > available(line);
        note.setText("Price is per " + line.optString("unit") + ". Available: " + CableUnits.text(available(line))
                + " " + line.optString("unit"));
        note.setTextColor(getColor(tooMuch ? R.color.notif_dot : R.color.home_nav_inactive));
        note.setVisibility(android.view.View.VISIBLE);
    }

    private static double number(String text) {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private interface Typed {
        void changed(String value);
    }

    private static TextWatcher after(Typed typed) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { typed.changed(s.toString()); }
        };
    }

    private void step(JSONObject line, TextView qty, TextView over, int by) {
        int max = limit(line);
        int n = line.optInt("qty") + by;
        boolean tooMany = n > max;
        if (tooMany && by > 0) n = max;
        n = Math.max(1, n);
        qty.setText(String.valueOf(n));
        put(line, "qty", n);
        warn(over, line, tooMany);
    }

    private void put(JSONObject line, String key, Object value) {
        try {
            line.put(key, value);
        } catch (JSONException ignored) { }
        Cart.save(this, items);
        showTotal();
    }

    private void showTotal() {
        double sum = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject line = items.optJSONObject(i);
            sum += Math.round(line.optDouble("price", 0) * line.optDouble("qty", 0) * 100) / 100.0;
        }
        total.setText(String.format(Locale.US, "Rs. %.2f", sum));
        save.setEnabled(items.length() > 0);
        save.setAlpha(items.length() > 0 ? 1f : 0.5f);
    }

    /** The bill to check. Nothing is sent to the server until Confirm is tapped. */
    private void showBill(String name, String phone) {
        if (stock == null) {
            toast("Stock not loaded yet");
            loadStock();
            return;
        }
        for (int i = 0; i < items.length(); i++) {
            JSONObject line = items.optJSONObject(i);
            if (line.optBoolean("cable")) {
                if (!(line.optDouble("qty", 0) > 0) || line.optDouble("qty") > available(line)) {
                    toast(line.optString("name") + ": enter a length up to " + CableUnits.text(available(line))
                            + " " + line.optString("unit"));
                    return;
                }
            } else if (line.optInt("qty") > limit(line)) {
                toast(line.optString("name") + ": limit is " + limit(line));
                return;
            }
            if (!(line.optDouble("price", 0) > 0)) {
                toast("Enter the amount for " + line.optString("name"));
                return;
            }
        }
        ImageView view = new ImageView(this);
        view.setImageBitmap(BillImage.draw(this, items, name, 0));
        view.setAdjustViewBounds(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(view);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setView(scroll)
                .setNegativeButton("Back", null)
                .setPositiveButton("Confirm", (dialog, which) -> send(name, phone))
                .show();
    }

    private void send(String name, String phone) {
        JSONObject body = new JSONObject();
        try {
            body.put("name", name).put("phone", phone).put("items", items);
        } catch (JSONException e) {
            return;
        }
        save.setEnabled(false);
        new QrManager(this, new SessionManager(this).getToken()).addSale(body, new ApiCallback() {
            @Override
            public void onSuccess(JSONObject response) {
                toast(response.optString("message"));
                if (response.optBoolean("success")) {
                    Cart.save(SaleActivity.this, new JSONArray());
                    android.graphics.Bitmap bill =
                            BillImage.draw(SaleActivity.this, items, name, response.optInt("invoice_id"));
                    LastBill.save(SaleActivity.this, bill, phone);
                    LastBill.show(SaleActivity.this, bill, phone, SaleActivity.this::finish);
                } else {
                    save.setEnabled(true);
                }
            }

            @Override
            public void onError(String message) {
                toast(message);
                save.setEnabled(true);
            }
        });
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    /** The product photo; a box icon if this line has none. */
    private void loadPhoto(ImageView view, String url) {
        if (url.isEmpty()) {
            view.setImageResource(R.drawable.ic_box);
            return;
        }
        VolleySingleton.getInstance(getApplicationContext()).getImageLoader().get(url,
                com.android.volley.toolbox.ImageLoader.getImageListener(view, R.drawable.ic_box, R.drawable.ic_box),
                300, 300);
    }
}
