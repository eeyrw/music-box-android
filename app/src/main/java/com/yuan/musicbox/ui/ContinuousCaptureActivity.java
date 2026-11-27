package com.yuan.musicbox.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.ResultMetadataType;
import com.google.zxing.ResultPoint;
import com.google.zxing.client.android.BeepManager;
import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.BarcodeResult;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;
import com.journeyapps.barcodescanner.DefaultDecoderFactory;
import com.yuan.musicbox.R;
import com.yuan.musicbox.skin.ThemeUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * This sample performs continuous scanning, displaying the barcode and source image whenever
 * a barcode is scanned.
 */
public class ContinuousCaptureActivity extends BaseActivity {
    private static final String TAG = "ContinuousCapture";
    private static final int REQUEST_CAMERA = 1;

    private DecoratedBarcodeView barcodeView;
    private BeepManager beepManager;
    private ImageButton btnTorch;
    private boolean torchOn;
    private String lastText;

    private BarcodeCallback callback = new BarcodeCallback() {
        @Override
        public void barcodeResult(BarcodeResult result) {
            //if(result.getText() == null || result.getText().equals(lastText)) {
            // Prevent duplicate scans
            //    return;
            //}

            //lastText = result.getText();
            //barcodeView.setStatusText(result.getText());
            if (result.getBarcodeFormat() == BarcodeFormat.QR_CODE) {
                beepManager.playBeepSoundAndVibrate();

                //Added preview of scanned barcode
                ImageView imageView = findViewById(R.id.barcodePreview);
                imageView.setImageBitmap(result.getBitmapWithResultPoints(Color.YELLOW));
                imageView.setVisibility(View.VISIBLE);

                Intent intent = getIntent();
                //这里使用bundle绷带来传输数据
                Bundle bundle = new Bundle();
                //传输的内容仍然是键值对的形式
                Map<ResultMetadataType, Object> metaData = result.getResultMetadata();
                Object segmentsObj = metaData != null
                        ? metaData.get(ResultMetadataType.BYTE_SEGMENTS) : null;

                byte[] payload = null;
                if (segmentsObj instanceof List) {
                    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                    boolean hasData = false;
                    for (Object segment : (List<?>) segmentsObj) {
                        if (segment instanceof byte[]) {
                            try {
                                outputStream.write((byte[]) segment);
                                hasData = true;
                            } catch (IOException e) {
                                Log.w(TAG, "Unable to append QR segment", e);
                            }
                        }
                    }
                    if (hasData) {
                        payload = outputStream.toByteArray();
                    }
                }

                // 有些二维码不提供 BYTE_SEGMENTS，退回原始字节
                if (payload == null) {
                    payload = result.getRawBytes();
                }

                if (payload == null || payload.length == 0) {
                    barcodeView.setStatusText(getString(R.string.qr_no_data));
                    return;
                }

                bundle.putByteArray("songContent", payload);
                intent.putExtras(bundle);
                setResult(RESULT_OK, intent);
                barcodeView.pause();
                finish();
            }

        }

        @Override
        public void possibleResultPoints(List<ResultPoint> resultPoints) {
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.continuous_scan);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        btnTorch = findViewById(R.id.btnTorch);
        btnTorch.setOnClickListener(v -> toggleTorch());

        barcodeView = findViewById(R.id.barcode_scanner);
        Collection<BarcodeFormat> formats = Arrays.asList(BarcodeFormat.QR_CODE);
        barcodeView.getBarcodeView().setDecoderFactory(new DefaultDecoderFactory(formats));
        barcodeView.initializeFromIntent(getIntent());
        barcodeView.decodeContinuous(callback);
        barcodeView.setStatusText(getString(R.string.qr_hint));
        TextView statusView = barcodeView.getStatusView();
        if (statusView != null) {
            statusView.setTextColor(ThemeUtils.color(this, R.attr.skinTextPrimary));
        }

        beepManager = new BeepManager(this);
    }

    private void toggleTorch() {
        torchOn = !torchOn;
        if (torchOn) {
            barcodeView.setTorchOn();
            btnTorch.setImageResource(R.drawable.ic_flash_on);
            btnTorch.setContentDescription(getString(R.string.torch_on));
        } else {
            barcodeView.setTorchOff();
            btnTorch.setImageResource(R.drawable.ic_flash_off);
            btnTorch.setContentDescription(getString(R.string.torch_off));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (hasCameraPermission()) {
            barcodeView.resume();
            if (torchOn) {
                barcodeView.setTorchOn();
            }
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_CAMERA) {
            return;
        }
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            barcodeView.resume();
            if (torchOn) {
                barcodeView.setTorchOn();
            }
        } else {
            Toast.makeText(this, R.string.camera_permission_required, Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    protected void onPause() {
        super.onPause();

        barcodeView.pause();
    }

    public void pause(View view) {
        barcodeView.pause();
    }

    public void resume(View view) {
        barcodeView.resume();
    }

    public void triggerScan(View view) {
        barcodeView.decodeSingle(callback);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return barcodeView.onKeyDown(keyCode, event) || super.onKeyDown(keyCode, event);
    }
}
