package cz.absolutno.sifry.kody;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.scan.CameraPermission;
import cz.absolutno.sifry.common.widget.SwipeCallback;
import cz.absolutno.sifry.zapisnik.ZapisnikTeamActivity;

/** The tab "Decode": the codes that were read, the newest on top. */
public final class KodyDFragment extends AbstractDFragment implements KodyModel.Listener, SwipeCallback.Actions {

    private static final int GALLERY = 1, FILES = 2, CLIPBOARD = 3;
    /** A longer value of a detail is under its title, not next to it. */
    private static final int SHORT_VALUE = 32;

    private KodyModel model;
    private RecyclerView list;
    private View empty, emptyHint, progress, camera, picture;
    private final Adapter adapter = new Adapter();
    /** The codes whose details are unfolded. */
    private final Map<ReadCode, Boolean> unfolded = new IdentityHashMap<>();

    private final ActivityResultLauncher<Intent> scanner = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                Object code = result.getResultCode() != Activity.RESULT_OK || data == null ? null : data.getSerializableExtra(CodeScanActivity.EXTRA_CODE);
                if (code instanceof ReadCode)
                    KodyModel.of(this).add(Collections.singletonList((ReadCode) code));
            });
    private final ActivityResultLauncher<PickVisualMediaRequest> gallery = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), this::read);
    private final ActivityResultLauncher<String[]> files = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::read);

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        View v = inflater.inflate(R.layout.kodyd_layout, container, false);
        model = KodyModel.of(this);
        empty = v.findViewById(R.id.kdEmpty);
        emptyHint = v.findViewById(R.id.kdEmptyHint);
        progress = v.findViewById(R.id.kdProgress);
        camera = v.findViewById(R.id.kdCamera);
        picture = v.findViewById(R.id.kdPicture);
        list = v.findViewById(R.id.kdList);
        list.setLayoutManager(new LinearLayoutManager(v.getContext()));
        list.setItemAnimator(null); // the cards change their heights
        list.setAdapter(adapter);
        SwipeCallback swipe = new SwipeCallback(v.getContext(), this, "", SwipeCallback.BLUE, getString(R.string.tZSmaz), SwipeCallback.RED);
        new ItemTouchHelper(swipe).attachToRecyclerView(list);
        boolean hasCamera = CameraPermission.hasCamera(v.getContext());
        camera.setVisibility(hasCamera ? View.VISIBLE : View.GONE);
        v.findViewById(R.id.kdGap).setVisibility(hasCamera ? View.VISIBLE : View.GONE);
        ((TextView) emptyHint.findViewById(R.id.kdEmptyText)).setText(hasCamera ? R.string.tKodyEmpty : R.string.tKodyEmptyNoCamera);
        camera.setOnClickListener(x -> scanner.launch(new Intent(requireContext(), CodeScanActivity.class)));
        picture.setOnClickListener(this::choosePicture);
        model.setListener(this);
        onCodesChanged();
        return v;
    }

    @Override
    public void onDestroyView() {
        model.setListener(null);
        list = null;
        super.onDestroyView();
    }

    // ---------------------------------------------------------------- the menu

    @Override
    protected int getMenuCaps() {
        return HAS_COPY | HAS_CLEAR;
    }

    @Override
    protected String onCopy() {
        return model.codes().isEmpty() ? null : model.codes().get(0).content();
    }

    @Override
    protected void onClear() {
        model.clearCodes();
    }

    // ---------------------------------------------------------------- reading of pictures

    private void choosePicture(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add(Menu.NONE, GALLERY, Menu.NONE, R.string.tZPhotoLibrary);
        popup.getMenu().add(Menu.NONE, FILES, Menu.NONE, R.string.tZFilePick);
        popup.getMenu().add(Menu.NONE, CLIPBOARD, Menu.NONE, R.string.tZTeamPaste);
        popup.setOnMenuItemClickListener(item -> {
            try {
                if (item.getItemId() == GALLERY)
                    gallery.launch(new PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
                else if (item.getItemId() == FILES)
                    files.launch(new String[]{"image/*"});
                else
                    paste();
            } catch (ActivityNotFoundException e) {
                Utils.toast(R.string.tKodyNoImage);
            }
            return true;
        });
        popup.show();
    }

    private void paste() {
        ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        Uri uri = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getUri();
        if (uri == null)
            Utils.toast(R.string.tKodyNoImage);
        else
            read(uri);
    }

    private void read(Uri uri) {
        if (uri != null)
            KodyModel.of(this).read(requireContext(), uri);
    }

    @Override
    public void onNothing(boolean picture) {
        Utils.toast(picture ? R.string.tKodyNothing : R.string.tKodyNoImage);
    }

    @Override
    public void onCodesChanged() {
        if (list == null)
            return;
        boolean none = model.codes().isEmpty(), reading = model.isReading();
        list.setVisibility(none ? View.GONE : View.VISIBLE);
        empty.setVisibility(none || reading ? View.VISIBLE : View.GONE);
        emptyHint.setVisibility(none && !reading ? View.VISIBLE : View.GONE);
        progress.setVisibility(reading ? View.VISIBLE : View.GONE);
        camera.setEnabled(!reading);
        picture.setEnabled(!reading);
        boolean added = !none && adapter.first != model.codes().get(0);
        adapter.first = none ? null : model.codes().get(0);
        adapter.notifyDataSetChanged();
        if (added)
            list.scrollToPosition(0);
    }

    // ---------------------------------------------------------------- the list

    @Override
    public boolean canSwipe(int position, int direction) {
        return direction == ItemTouchHelper.LEFT;
    }

    @Override
    public void onSwiped(int position, int direction) {
        if (position < model.codes().size())
            model.remove(model.codes().get(position));
    }

    private void showMenu(View card, ReadCode code) {
        PopupMenu popup = new PopupMenu(requireContext(), card, Gravity.END);
        popup.getMenu().add(R.string.tZSmaz);
        popup.setOnMenuItemClickListener(item -> {
            model.remove(code);
            return true;
        });
        popup.show();
    }

    private final class Adapter extends RecyclerView.Adapter<Holder> {
        /** The code on top when the list was shown the last time. */
        private ReadCode first;

        @Override
        public int getItemCount() {
            return model == null ? 0 : model.codes().size();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.kodyd_item, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.bind(model.codes().get(position));
        }
    }

    private final class Holder extends RecyclerView.ViewHolder {
        private final TextView type, content, link, details;
        private final View binary, linkLine;
        private final LinearLayout facts;

        Holder(View v) {
            super(v);
            type = v.findViewById(R.id.kiType);
            binary = v.findViewById(R.id.kiBinary);
            content = v.findViewById(R.id.kiContent);
            link = v.findViewById(R.id.kiLink);
            linkLine = v.findViewById(R.id.kiLinkLine);
            details = v.findViewById(R.id.kiDetails);
            facts = v.findViewById(R.id.kiFacts);
        }

        void bind(final ReadCode code) {
            type.setText(code.type.title);
            binary.setVisibility(code.text == null ? View.VISIBLE : View.GONE);
            content.setText(code.content());
            content.setTypeface(code.text == null ? Typeface.MONOSPACE : Typeface.DEFAULT);
            content.setOnClickListener(v -> Utils.copyExact(requireActivity(), code.content()));
            View.OnLongClickListener menu = v -> {
                showMenu(content, code);
                return true;
            };
            content.setOnLongClickListener(menu);
            itemView.setOnLongClickListener(menu);

            // The link to a team game is a web address as well, but there is no point in opening it in the browser.
            final boolean team = code.text != null && ZapisnikTeamActivity.isLink(code.text);
            final String address = code.link();
            link.setVisibility(team || address != null ? View.VISIBLE : View.GONE);
            linkLine.setVisibility(link.getVisibility());
            link.setText(team ? R.string.tKodyJoin : R.string.tKodyOpen);
            link.setOnClickListener(v -> {
                if (team)
                    ZapisnikTeamActivity.join(requireActivity(), code.text);
                else
                    open(address);
            });

            boolean open = unfolded.containsKey(code);
            details.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, open ? R.drawable.ic_fold : R.drawable.ic_unfold, 0);
            details.setOnClickListener(v -> {
                if (unfolded.remove(code) == null)
                    unfolded.put(code, true);
                bind(code);
            });
            facts.setVisibility(open ? View.VISIBLE : View.GONE);
            facts.removeAllViews();
            if (open)
                for (KodyTexts.Fact f : KodyTexts.facts(code, getResources().getConfiguration().locale, KodyDFragment.this::getString))
                    facts.addView(row(f));
        }

        private View row(final KodyTexts.Fact fact) {
            boolean isShort = fact.value.length() <= SHORT_VALUE;
            View v = LayoutInflater.from(itemView.getContext()).inflate(isShort ? R.layout.kodyd_fact : R.layout.kodyd_fact_long, facts, false);
            ((TextView) v.findViewById(R.id.kfTitle)).setText(fact.title);
            ((TextView) v.findViewById(R.id.kfValue)).setText(fact.value);
            v.setOnClickListener(x -> Utils.copyExact(requireActivity(), fact.value));
            return v;
        }
    }

    private void open(String address) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
        } catch (ActivityNotFoundException e) {
            Utils.toast(R.string.tKodyNoBrowser);
        }
    }

}
