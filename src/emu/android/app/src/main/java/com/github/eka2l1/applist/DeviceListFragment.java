/*
 * Copyright (c) 2020 EKA2L1 Team
 *
 * This file is part of EKA2L1 project.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package com.github.eka2l1.applist;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.text.Html;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.documentfile.provider.DocumentFile;
import androidx.fragment.app.Fragment;

import com.github.eka2l1.R;
import com.github.eka2l1.emu.Emulator;
import com.github.eka2l1.ngage.FirmwarePack;
import com.github.eka2l1.ngage.NGageLibrary;
import com.github.eka2l1.util.AppUtils;
import com.github.eka2l1.util.FileUtils;
import com.github.eka2l1.util.PickDirResultContract;
import com.github.eka2l1.util.SAFDirResultContract;
import com.skydoves.expandablelayout.ExpandableLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

import io.reactivex.Completable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.observers.DisposableCompletableObserver;
import io.reactivex.schedulers.Schedulers;

import static com.github.eka2l1.emu.Constants.KEY_RESTART;

public class DeviceListFragment extends Fragment {
    private enum INSTALL_MODE {DEVICE_DUMP, FIRMWARE, FIRMWARE_PACK_ZIP, FIRMWARE_PACK_FOLDER}

    private final CompositeDisposable disposables = new CompositeDisposable();
    private INSTALL_MODE mode = INSTALL_MODE.DEVICE_DUMP;
    private LinearLayout llRpkg;
    private TextView tvRPKG;
    private TextView tvROM;
    private TextView tvVPL;
    private TextView tvPack;
    private TextView tvRPKGNote;
    private CheckBox cbIsolateDrives;

    private String packSelection;
    private boolean firmwareSet, rpkgSet, romSet, needRpkg, packSet;
    private ArrayAdapter<String> deviceAdapter;
    private final ActivityResultLauncher<String[]> openVplLauncher = registerForActivityResult(
            FileUtils.getFilePicker(),
            this::onVPLResult);
    private final ActivityResultLauncher<Void> openVplFolderLauncher = registerForActivityResult(
            FileUtils.getDirPicker(),
            this::onVPLFolderResult);
    private final ActivityResultLauncher<String[]> openRpkgLauncher = registerForActivityResult(
            FileUtils.getFilePicker(),
            this::onRpkgResult);
    private final ActivityResultLauncher<String[]> openRomLauncher = registerForActivityResult(
            FileUtils.getFilePicker(),
            this::onRomResult);
    private final ActivityResultLauncher<String[]> openPackZipLauncher = registerForActivityResult(
            FileUtils.getFilePicker(),
            this::onPackZipResult);
    private final ActivityResultLauncher<Void> openPackPathLauncher = registerForActivityResult(
            new PickDirResultContract(),
            this::onPackFolderResult);
    private final ActivityResultLauncher<Void> openPackTreeLauncher = registerForActivityResult(
            new SAFDirResultContract(true),
            this::onPackFolderResult);

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_devicelist, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setHasOptionsMenu(true);
        ActionBar actionBar = ((AppCompatActivity) requireActivity()).getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setTitle(R.string.devices);
        }

        LinearLayout llFirmware = view.findViewById(R.id.ll_firmware);
        LinearLayout llRom = view.findViewById(R.id.ll_rom);
        llRpkg = view.findViewById(R.id.ll_rpkg);
        LinearLayout llPack = view.findViewById(R.id.ll_firmware_pack);

        tvVPL = view.findViewById(R.id.tv_firmware);
        tvRPKG = view.findViewById(R.id.tv_rpkg);
        tvROM = view.findViewById(R.id.tv_rom);
        tvPack = view.findViewById(R.id.tv_firmware_pack);
        tvRPKGNote = view.findViewById(R.id.tv_additional_note);

        ArrayList<String> devices = new ArrayList<>(Arrays.asList(Emulator.getDevices()));
        deviceAdapter = new ArrayAdapter<>(requireActivity(), android.R.layout.simple_list_item_1, devices);
        Spinner spDevice = view.findViewById(R.id.sp_device_list);
        spDevice.setAdapter(deviceAdapter);
        spDevice.setSelection(Emulator.getCurrentDevice(), false);
        spDevice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                Emulator.setCurrentDevice(position, false);
                NGageLibrary.setFullMode(requireContext(), true);
                getParentFragmentManager().setFragmentResult(KEY_RESTART, new Bundle());
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        Button renameButton = view.findViewById(R.id.bt_rename_device);
        renameButton.setOnClickListener(v -> {
            AlertDialog.Builder inputNameBuilder = new AlertDialog.Builder(getContext());
            inputNameBuilder.setTitle(getString(R.string.enter_new_name));

            final EditText inputNameField = new EditText(getContext());
            inputNameField.setInputType(InputType.TYPE_CLASS_TEXT);

            LinearLayout containLayout = new LinearLayout(getContext());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);

            params.setMargins(20, 0, 20, 0);
            containLayout.addView(inputNameField, params);
            inputNameBuilder.setView(containLayout);

            inputNameBuilder.setPositiveButton(getString(android.R.string.ok), (dialogInterface, i) -> {
                Emulator.setDeviceName(Emulator.getCurrentDevice(), inputNameField.getText().toString());
                updateDeviceList();
            });
            inputNameBuilder.setNegativeButton(getString(android.R.string.cancel),
                    (dialogInterface, i) -> dialogInterface.cancel());

            inputNameBuilder.show();
        });

        Button deleteButton = view.findViewById(R.id.bt_delete_device);
        deleteButton.setOnClickListener(v -> new AlertDialog.Builder(getContext())
                .setTitle(R.string.delete_device_title)
                .setMessage(R.string.delete_device_message)
                .setPositiveButton(R.string.action_context_delete, (dialogInterface, i) -> {
                    if (Emulator.deleteDevice(Emulator.getCurrentDevice())) {
                        AppUtils.restart(requireContext());
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());

        Button rescanButton = view.findViewById(R.id.bt_rescan_devices);
        rescanButton.setOnClickListener(v -> {
            Emulator.rescanDevices();

            updateDeviceList();
            spDevice.setSelection(Emulator.getCurrentDevice(), false);
            getParentFragmentManager().setFragmentResult(KEY_RESTART, new Bundle());
            Toast.makeText(getContext(), R.string.completed, Toast.LENGTH_SHORT).show();
        });

        ExpandableLayout recommendedDevicesLayout = view.findViewById(R.id.ex_recommended_device);
        recommendedDevicesLayout.parentLayout.setOnClickListener(v -> {
            if (recommendedDevicesLayout.isExpanded()) {
                recommendedDevicesLayout.collapse();
            } else {
                recommendedDevicesLayout.expand();
            }
        });
        TextView tvWikiInfo = view.findViewById(R.id.tv_wiki_info);
        tvWikiInfo.setMovementMethod(LinkMovementMethod.getInstance());
        String message = String.valueOf(getText(R.string.wiki_info)) +
                getText(R.string.wiki_link);
        tvWikiInfo.setText(Html.fromHtml(message));

        cbIsolateDrives = view.findViewById(R.id.cb_isolate_drives);

        Spinner spInstallMethod = view.findViewById(R.id.sp_device_install_method);
        spInstallMethod.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                packSet = false;
                packSelection = null;
                tvPack.setText(R.string.path_to_firmware_pack);
                if (position == 0) {
                    mode = INSTALL_MODE.DEVICE_DUMP;
                    tvRPKGNote.setText(R.string.install_device_note_may_need_rpkg);
                    tvRPKGNote.setVisibility(View.VISIBLE);
                    llRom.setVisibility(View.VISIBLE);
                    llRpkg.setVisibility(needRpkg ? View.VISIBLE : View.GONE);
                    llFirmware.setVisibility(View.GONE);
                    llPack.setVisibility(View.GONE);
                    cbIsolateDrives.setVisibility(View.VISIBLE);
                } else if (position == 1) {
                    mode = INSTALL_MODE.FIRMWARE;
                    tvRPKGNote.setVisibility(View.GONE);
                    llFirmware.setVisibility(View.VISIBLE);
                    llRpkg.setVisibility(View.GONE);
                    llRom.setVisibility(View.GONE);
                    llPack.setVisibility(View.GONE);
                    cbIsolateDrives.setVisibility(View.VISIBLE);
                } else if (position == 2) {
                    mode = INSTALL_MODE.FIRMWARE_PACK_ZIP;
                    tvRPKGNote.setText(R.string.install_device_pack_note);
                    tvRPKGNote.setVisibility(View.VISIBLE);
                    llFirmware.setVisibility(View.GONE);
                    llRpkg.setVisibility(View.GONE);
                    llRom.setVisibility(View.GONE);
                    llPack.setVisibility(View.VISIBLE);
                    cbIsolateDrives.setVisibility(View.GONE);
                } else {
                    mode = INSTALL_MODE.FIRMWARE_PACK_FOLDER;
                    tvRPKGNote.setText(R.string.install_device_pack_note);
                    tvRPKGNote.setVisibility(View.VISIBLE);
                    llFirmware.setVisibility(View.GONE);
                    llRpkg.setVisibility(View.GONE);
                    llRom.setVisibility(View.GONE);
                    llPack.setVisibility(View.VISIBLE);
                    cbIsolateDrives.setVisibility(View.GONE);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        Button btRPKG = view.findViewById(R.id.bt_rpkg);
        btRPKG.setOnClickListener(v -> openRpkgLauncher.launch(new String[]{".RPKG", ".rpkg"}));
        Button btROM = view.findViewById(R.id.bt_rom);
        btROM.setOnClickListener(v -> openRomLauncher.launch(new String[]{".ROM", ".rom"}));
        Button btFirmware = view.findViewById(R.id.bt_firmware);
        if (FileUtils.isExternalStorageLegacy()) {
            btFirmware.setOnClickListener(v -> openVplLauncher.launch(new String[]{".VPL", ".vpl"}));
        } else {
            btFirmware.setOnClickListener(v -> openVplFolderLauncher.launch(null));
        }
        Button btPack = view.findViewById(R.id.bt_firmware_pack);
        btPack.setOnClickListener(v -> {
            if (mode == INSTALL_MODE.FIRMWARE_PACK_ZIP) {
                openPackZipLauncher.launch(new String[]{".zip", ".ZIP"});
            } else if (FileUtils.hasDirectStorageAccess()) {
                openPackPathLauncher.launch(null);
            } else {
                openPackTreeLauncher.launch(null);
            }
        });
        Button btInstall = view.findViewById(R.id.bt_device_install);
        btInstall.setOnClickListener(v -> installDevice());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        disposables.clear();
    }

    private void onVPLResult(String path) {
        if (path == null) {
            return;
        }
        tvVPL.setText(path);
        firmwareSet = true;
    }

    private void onVPLFolderResult(String path) {
        if (path == null) {
            return;
        }
        Uri uri = Uri.parse(path);
        DocumentFile root = DocumentFile.fromTreeUri(requireContext(), uri);
        if (root == null) {
            return;
        }
        DocumentFile packRoot = FirmwarePack.findPackRoot(root);
        if (packRoot != null) {
            packSelection = path;
            packSet = true;
            mode = INSTALL_MODE.FIRMWARE_PACK_FOLDER;
            tvPack.setText(path);
            installFirmwarePack();
            return;
        }
        DocumentFile[] dfList = root.listFiles();
        ArrayList<String> paths = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        for (DocumentFile df : dfList) {
            String name = df.getName();
            if (name != null && name.toLowerCase(Locale.ROOT).endsWith(".vpl")) {
                paths.add(df.getUri().toString());
                names.add(name);
            }
        }

        if (paths.size() > 0) {
            AlertDialog builder = new AlertDialog.Builder(requireContext())
                    .setItems(names.toArray(new String[0]), (dialogInterface, i) -> {
                        tvVPL.setText(paths.get(i));
                        firmwareSet = true;
                    })
                    .create();
            builder.show();
        } else {
            Toast.makeText(getContext(), R.string.install_device_vpl_invalid_msg, Toast.LENGTH_LONG).show();
        }
    }

    private void onPackZipResult(String path) {
        if (path == null) {
            return;
        }
        packSelection = path;
        packSet = true;
        tvPack.setText(path);
    }

    private void onPackFolderResult(String path) {
        if (path == null) {
            return;
        }
        packSelection = path;
        packSet = true;
        tvPack.setText(path);
    }

    private void onRpkgResult(String path) {
        if (path == null) {
            return;
        }
        tvRPKG.setText(path);
        rpkgSet = true;
    }

    private void onRomResult(String path) {
        if (path == null) {
            return;
        }
        tvROM.setText(path);
        romSet = true;

        if (Emulator.doesRomNeedRPKG(path)) {
            needRpkg = true;
            llRpkg.setVisibility(View.VISIBLE);
        } else {
            needRpkg = false;
            llRpkg.setVisibility(View.GONE);
        }
    }

    private void updateDeviceList() {
        deviceAdapter.clear();
        deviceAdapter.addAll(Emulator.getDevices());
        deviceAdapter.notifyDataSetChanged();
    }

    private ProgressDialog showProgress() {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        ProgressDialog dialog = new ProgressDialog(activity);
        dialog.setIndeterminate(true);
        dialog.setProgressStyle(ProgressDialog.STYLE_SPINNER);
        dialog.setCancelable(false);
        dialog.setMessage(getText(R.string.processing));
        dialog.show();
        return dialog;
    }

    private void dismissQuietly(@Nullable ProgressDialog dialog) {
        if (dialog == null || !dialog.isShowing()) {
            return;
        }
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        try {
            dialog.dismiss();
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void installFirmwarePack() {
        if (!packSet || packSelection == null) {
            Toast.makeText(getContext(), R.string.error, Toast.LENGTH_SHORT).show();
            return;
        }
        ProgressDialog dialog = showProgress();
        Context app = requireContext().getApplicationContext();
        File dataDir = new File(Emulator.getEmulatorDir(), "data");
        String selected = packSelection;
        INSTALL_MODE selectedMode = mode;

        disposables.add(Completable.fromAction(() -> {
            if (selectedMode == INSTALL_MODE.FIRMWARE_PACK_ZIP) {
                FirmwarePack.installFromZipPath(app, selected, dataDir);
            } else if (NGageLibrary.isContentUri(selected)) {
                DocumentFile root = DocumentFile.fromTreeUri(app, Uri.parse(selected));
                DocumentFile packRoot = FirmwarePack.findPackRoot(root);
                if (packRoot == null) {
                    throw new IllegalArgumentException("No devices.yml + drives folder found in the selected folder.");
                }
                FirmwarePack.installFromDocument(app, packRoot, dataDir);
            } else {
                File packRoot = FirmwarePack.findPackRoot(new File(selected));
                if (packRoot == null) {
                    throw new IllegalArgumentException("No devices.yml + drives folder found in the selected folder.");
                }
                FirmwarePack.installFromFolder(packRoot, dataDir);
            }
        }).subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribeWith(new DisposableCompletableObserver() {
                    @Override
                    public void onComplete() {
                        dismissQuietly(dialog);
                        NGageLibrary.setFullMode(app, true);
                        Toast.makeText(app, R.string.completed, Toast.LENGTH_SHORT).show();
                        AppUtils.restart(app);
                    }

                    @Override
                    public void onError(@NonNull Throwable e) {
                        dismissQuietly(dialog);
                        if (!isAdded()) {
                            return;
                        }
                        String detail = e.getMessage() != null ? "\n" + e.getMessage() : "";
                        Toast.makeText(getContext(), getString(R.string.fail_to_install_preconfigured_pack) + detail,
                                Toast.LENGTH_LONG).show();
                    }
                }));
    }

    @SuppressLint("CheckResult")
    private void installDevice() {
        if (mode == INSTALL_MODE.FIRMWARE_PACK_ZIP || mode == INSTALL_MODE.FIRMWARE_PACK_FOLDER) {
            installFirmwarePack();
            return;
        }
        if (mode == INSTALL_MODE.DEVICE_DUMP && ((needRpkg && !rpkgSet) || !romSet)) {
            Toast.makeText(getContext(), R.string.error, Toast.LENGTH_SHORT).show();
            return;
        } else if (mode == INSTALL_MODE.FIRMWARE && !firmwareSet) {
            Toast.makeText(getContext(), R.string.error, Toast.LENGTH_SHORT).show();
            return;
        }
        ProgressDialog dialog = showProgress();
        Completable completable;
        boolean isolateDrives = cbIsolateDrives.isChecked();
        if (mode == INSTALL_MODE.DEVICE_DUMP) {
            String rpkg = needRpkg ? tvRPKG.getText().toString() : "";
            String rom = tvROM.getText().toString();
            completable = Emulator.subscribeInstallDevice(rpkg, rom, true, isolateDrives);
        } else {
            String vplPath = tvVPL.getText().toString();
            completable = Emulator.subscribeInstallDevice("", vplPath, false, isolateDrives);
        }
        disposables.add(completable.subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribeWith(new DisposableCompletableObserver() {
                    @Override
                    public void onComplete() {
                        dismissQuietly(dialog);
                        if (!isAdded()) {
                            return;
                        }
                        NGageLibrary.setFullMode(requireContext(), true);
                        updateDeviceList();
                        getParentFragmentManager().setFragmentResult(KEY_RESTART, new Bundle());

                        Toast.makeText(getContext(), R.string.completed, Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(@NonNull Throwable e) {
                        dismissQuietly(dialog);
                        if (!isAdded()) {
                            return;
                        }

                        int code = -1;
                        try {
                            code = Integer.parseInt(e.getMessage());
                        } catch (NumberFormatException ignored) {
                        }
                        CharSequence errorToDisplay = getText(R.string.error);

                        switch (code) {
                            case Emulator.INSTALL_DEVICE_ERROR_ALREADY_EXIST:
                                errorToDisplay = getText(R.string.install_already_exist);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_DETERMINE_PRODUCT_FAIL:
                                errorToDisplay = getText(R.string.install_product_determine_fail);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_INSUFFICENT:
                                errorToDisplay = getText(R.string.install_rpkg_insufficent_size);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_NOT_EXIST:
                                errorToDisplay = getText(R.string.install_rpkg_file_not_found);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_RPKG_CORRUPT:
                                errorToDisplay = getText(R.string.install_rpkg_corrupt);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_ROM_FAIL_TO_COPY:
                                errorToDisplay = getText(R.string.install_rom_fail_to_copy);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_VPL_FILE_INVALID:
                                errorToDisplay = getText(R.string.install_device_vpl_invalid_msg);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_ROM_CORRUPTED:
                                errorToDisplay = getText(R.string.install_device_rom_corrupt_msg);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_ROFS_CORRUPTED:
                                errorToDisplay = getText(R.string.install_device_rofs_corrupt_msg);
                                break;

                            case Emulator.INSTALL_DEVICE_ERROR_FPSX_CORRUPTED:
                                errorToDisplay = getText(R.string.install_device_fpsx_corrupt_msg);
                                break;

                            default:
                                if (e.getMessage() != null && !e.getMessage().isEmpty()) {
                                    errorToDisplay = getString(R.string.error) + " (" + e.getMessage() + ")";
                                }
                                break;
                        }

                        Toast.makeText(getContext(), errorToDisplay, Toast.LENGTH_LONG).show();
                    }
                }));
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getParentFragmentManager().popBackStackImmediate();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
