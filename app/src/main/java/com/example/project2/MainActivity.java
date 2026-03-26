package com.example.project2;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.project2.databinding.ActivityMainBinding;

import android.view.Menu;
import android.view.MenuItem;

import com.example.project2.data.local.ShoppingDatabase;
import com.example.project2.data.local.auth.AuthManager;
import com.example.project2.data.local.entity.Category;
import com.example.project2.data.local.model.ProductWithCategory;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import java.util.ArrayList;
import com.example.project2.ui.auth.LoginActivity;
import com.example.project2.ui.category.CategoriesActivity;
import com.example.project2.ui.product.ProductAdapter;
import com.example.project2.ui.checkout.CheckoutActivity;
import com.example.project2.ui.product.ProductListActivity;
import com.example.project2.ui.product.ProductDetailActivity;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.Toast;
import androidx.recyclerview.widget.GridLayoutManager;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private final ExecutorService homeExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ShoppingDatabase database;
    private ProductAdapter adapter;
    private int currentCategoryId = -1;
    private final List<Integer> categoryIds = new ArrayList<>();
    private boolean isSpinnerReady = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        binding.toolbar.setTitle(R.string.app_name);
        database = ShoppingDatabase.getInstance(this);

        adapter = new ProductAdapter(this, productId -> {
            Intent intent = new Intent(MainActivity.this, ProductDetailActivity.class);
            intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, productId);
            startActivity(intent);
        });

        int spanCount = 2;
        binding.recyclerProducts.setLayoutManager(new GridLayoutManager(this, spanCount));
        binding.recyclerProducts.setAdapter(adapter);
        binding.recyclerProducts.setHasFixedSize(true);

        int spacingPx = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                12,
                getResources().getDisplayMetrics()
        );
        binding.recyclerProducts.addItemDecoration(new GridSpacingItemDecoration(spanCount, spacingPx));

        binding.progressLoading.setVisibility(View.VISIBLE);
        // Keep the toolbar/header visible while loading products.
        binding.toolbar.setVisibility(View.VISIBLE);

        binding.spinnerCategory.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!isSpinnerReady) return;
                if (position < 0 || position >= categoryIds.size()) return;

                currentCategoryId = categoryIds.get(position);
                loadProducts(currentCategoryId);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                // Keep current selection.
            }
        });

        loadCategoriesAndProducts();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        AuthManager authManager = new AuthManager(this);
        boolean loggedIn = authManager.isLoggedIn();

        // Hiển thị Login khi chưa đăng nhập, ẩn khi đã đăng nhập
        MenuItem loginItem = menu.findItem(R.id.action_login);
        if (loginItem != null) loginItem.setVisible(!loggedIn);

        // Hiển thị Logout khi đã đăng nhập, ẩn khi chưa đăng nhập
        MenuItem logoutItem = menu.findItem(R.id.action_logout);
        if (logoutItem != null) logoutItem.setVisible(loggedIn);

        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        // Handle action bar item clicks here. The action bar will
        // automatically handle clicks on the Home/Up button, so long
        // as you specify a parent activity in AndroidManifest.xml.
        int id = item.getItemId();

        if (id == R.id.action_home) {
            return true;
        }

        if (id == R.id.action_login) {
            startActivity(new Intent(MainActivity.this, LoginActivity.class));
            return true;
        }

        if (id == R.id.action_categories) {
            startActivity(new Intent(MainActivity.this, CategoriesActivity.class));
            return true;
        }

        if (id == R.id.action_product_list) {
            startActivity(new Intent(MainActivity.this, ProductListActivity.class));
            return true;
        }


        if (id == R.id.action_cart) {
            startActivity(new Intent(MainActivity.this, CheckoutActivity.class));
            return true;
        }

        if (id == R.id.action_logout) {
            AuthManager authManager = new AuthManager(MainActivity.this);
            authManager.logout();
            invalidateOptionsMenu(); // cập nhật lại menu
            startActivity(new Intent(MainActivity.this, LoginActivity.class));
            finish();
            return true;
        }


        return super.onOptionsItemSelected(item);
    }

    private void loadCategoriesAndProducts() {
        homeExecutor.execute(() -> {
            try {
                List<Category> categories = database.categoryDao().getAll();
                mainHandler.post(() -> setupCategorySpinner(categories));
            } catch (Exception e) {
                // Fallback: spinner chỉ có "All categories"
                mainHandler.post(() -> setupCategorySpinner(null));
            }
        });
    }

    private void setupCategorySpinner(List<Category> categories) {
        isSpinnerReady = false;

        categoryIds.clear();
        List<String> names = new ArrayList<>();
        names.add(getString(R.string.all_categories));
        categoryIds.add(-1); // -1 = all

        if (categories != null) {
            for (Category category : categories) {
                if (category == null) continue;
                names.add(category.getName());
                categoryIds.add(category.getCategoryId());
            }
        }

        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                names
        );
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        binding.spinnerCategory.setAdapter(spinnerAdapter);
        binding.spinnerCategory.setSelection(0);

        isSpinnerReady = true;
        currentCategoryId = -1;

        loadProducts(-1);
    }

    private void loadProducts(int categoryId) {
        // Show loader while fetching products.
        binding.progressLoading.setVisibility(View.VISIBLE);

        homeExecutor.execute(() -> {
            try {
                List<ProductWithCategory> products =
                        database.productDao().getProductsWithCategoryName(categoryId);

                mainHandler.post(() -> {
                    binding.progressLoading.setVisibility(View.GONE);
                    boolean isEmpty = products == null || products.isEmpty();
                    binding.textEmpty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                    adapter.submitList(products);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    binding.progressLoading.setVisibility(View.GONE);
                    binding.textEmpty.setVisibility(View.VISIBLE);
                    binding.textEmpty.setText(e.getMessage() == null ? "Load failed" : e.getMessage());
                    Toast.makeText(MainActivity.this, "Load products failed", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private static class GridSpacingItemDecoration extends androidx.recyclerview.widget.RecyclerView.ItemDecoration {
        private final int spanCount;
        private final int spacingPx;

        GridSpacingItemDecoration(int spanCount, int spacingPx) {
            this.spanCount = Math.max(1, spanCount);
            this.spacingPx = Math.max(0, spacingPx);
        }

        @Override
        public void getItemOffsets(android.graphics.Rect outRect, View view, androidx.recyclerview.widget.RecyclerView parent, androidx.recyclerview.widget.RecyclerView.State state) {
            int position = parent.getChildAdapterPosition(view);
            int column = position % spanCount;
            outRect.left = column * spacingPx / spanCount;
            outRect.right = spacingPx - (column + 1) * spacingPx / spanCount;
            outRect.top = spacingPx / 2;
            outRect.bottom = spacingPx / 2;
        }
    }
}