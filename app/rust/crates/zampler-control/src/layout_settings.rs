//! Modular magnetic layout editor & app settings state mirrored from
//! `ModularLayoutEditor.kt` — now covering ALL 5 workspaces:
//! Sample (0), Sequence (1), Mix (2), Timeline (3), and Browser (4).

use crate::types::{MAX_LAYOUT_PANELS, WORKSPACE_LAYOUT_COUNT};

#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq, Default)]
pub enum WorkspaceLayoutId {
    #[default]
    Sample = 0,
    Sequence = 1,
    Mix = 2,
    Timeline = 3,
    Browser = 4,
}

#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq, Default)]
pub enum ModularPanelId {
    #[default]
    Editor = 0,
    Pads = 1,
    SeqToolbar = 2,
    SeqGrid = 3,
    MixerHeader = 4,
    MixerStrips = 5,
    MixerMaster = 6,
    TimelineRuler = 7,
    TimelineLanes = 8,
    TimelineInspector = 9,
    BrowserRecents = 10,
    BrowserList = 11,
    BrowserPreview = 12,
}

#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct ModularPanelSpec {
    pub id: u8,
    pub workspace: u8,
    pub order: u8,
    pub hidden: u8,
    pub height_weight: f32,
    pub width_scale: f32,
    pub offset_x: f32,
    pub offset_y: f32,
}

impl Default for ModularPanelSpec {
    fn default() -> Self {
        Self {
            id: ModularPanelId::Editor as u8,
            workspace: WorkspaceLayoutId::Sample as u8,
            order: 0,
            hidden: 0,
            height_weight: 1.0,
            width_scale: 1.0,
            offset_x: 0.0,
            offset_y: 0.0,
        }
    }
}

pub const PAD_COUNT: usize = 64;
pub const TAB_COUNT: usize = 6;
pub const TOP_BAR_ITEM_COUNT: usize = 11;
pub const SEQ_BLOCK_COUNT: usize = 24;
pub const MIN_PAD_SIZE_SCALE: f32 = 0.72;
pub const MAX_PAD_SIZE_SCALE: f32 = 1.45;

#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct LayoutEditorState {
    pub panels: [ModularPanelSpec; MAX_LAYOUT_PANELS],
    pub panel_count: u8,
    pub snap_enabled: u8,
    pub active_preset_id: u8, // 0=Classic, 1=LivePads, 2=ProEditor, 3=Compact
    pub active_workspace: u8,
    pub snap_grid_dp: f32,
    pub ui_dpi_scale: f32,
    pub workspace_orders: [u8; WORKSPACE_LAYOUT_COUNT],
    pub rec_quantize_mode: u8, // 0=FREE, 1=1/16, 2=1/32
    pub tab_order: [u8; TAB_COUNT],
    pub pad_slot_order: [u8; PAD_COUNT],
    pub pad_sizes: [f32; PAD_COUNT],
    pub seq_block_order: [u8; SEQ_BLOCK_COUNT],
    pub top_bar_order: [u8; TOP_BAR_ITEM_COUNT],
    pub top_bar_on_bottom: u8, // 0=TOP, 1=BOTTOM
    pub top_bar_floating: u8,  // 0=DOCKED, 1=FREE_FLOAT
    pub sample_side_by_side: u8, // 0=STACKED, 1=SIDE_BY_SIDE
    pub top_bar_pos_x_frac: f32,
    pub top_bar_pos_y_frac: f32,
    pub top_bar_width_frac: f32,
    pub top_bar_scale: f32,
}

impl Default for LayoutEditorState {
    fn default() -> Self {
        let mut panels = [ModularPanelSpec::default(); MAX_LAYOUT_PANELS];
        let defaults: [(u8, u8, u8); 13] = [
            (ModularPanelId::Editor as u8, WorkspaceLayoutId::Sample as u8, 0),
            (ModularPanelId::Pads as u8, WorkspaceLayoutId::Sample as u8, 1),
            (ModularPanelId::SeqToolbar as u8, WorkspaceLayoutId::Sequence as u8, 0),
            (ModularPanelId::SeqGrid as u8, WorkspaceLayoutId::Sequence as u8, 1),
            (ModularPanelId::MixerHeader as u8, WorkspaceLayoutId::Mix as u8, 0),
            (ModularPanelId::MixerStrips as u8, WorkspaceLayoutId::Mix as u8, 1),
            (ModularPanelId::MixerMaster as u8, WorkspaceLayoutId::Mix as u8, 2),
            (ModularPanelId::TimelineRuler as u8, WorkspaceLayoutId::Timeline as u8, 0),
            (ModularPanelId::TimelineLanes as u8, WorkspaceLayoutId::Timeline as u8, 1),
            (ModularPanelId::TimelineInspector as u8, WorkspaceLayoutId::Timeline as u8, 2),
            (ModularPanelId::BrowserRecents as u8, WorkspaceLayoutId::Browser as u8, 0),
            (ModularPanelId::BrowserList as u8, WorkspaceLayoutId::Browser as u8, 1),
            (ModularPanelId::BrowserPreview as u8, WorkspaceLayoutId::Browser as u8, 2),
        ];
        for (idx, (id, ws, ord)) in defaults.iter().enumerate() {
            panels[idx] = ModularPanelSpec {
                id: *id,
                workspace: *ws,
                order: *ord,
                hidden: 0,
                height_weight: 1.0,
                width_scale: 1.0,
                offset_x: 0.0,
                offset_y: 0.0,
            };
        }
        let mut pad_slot_order = [0u8; PAD_COUNT];
        for i in 0..PAD_COUNT { pad_slot_order[i] = i as u8; }
        let mut seq_block_order = [0u8; SEQ_BLOCK_COUNT];
        for i in 0..SEQ_BLOCK_COUNT { seq_block_order[i] = i as u8; }
        Self {
            panels,
            panel_count: 13,
            snap_enabled: 1,
            active_preset_id: 0,
            active_workspace: WorkspaceLayoutId::Sample as u8,
            snap_grid_dp: 8.0,
            ui_dpi_scale: 1.0,
            workspace_orders: [0, 1, 2, 3, 4],
            rec_quantize_mode: 1,
            tab_order: [0, 1, 2, 3, 4, 5],
            pad_slot_order,
            pad_sizes: [1.0; PAD_COUNT],
            seq_block_order,
            top_bar_order: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10],
            top_bar_on_bottom: 0,
            top_bar_floating: 0,
            sample_side_by_side: 0,
            top_bar_pos_x_frac: 0.0,
            top_bar_pos_y_frac: 0.0,
            top_bar_width_frac: 1.0,
            top_bar_scale: 1.0,
        }
    }
}

impl LayoutEditorState {
    pub fn snap_dp(&self, raw_dp: f32) -> f32 {
        if self.snap_enabled == 0 || self.snap_grid_dp <= 0.1 {
            return raw_dp;
        }
        (raw_dp / self.snap_grid_dp).round() * self.snap_grid_dp
    }

    pub fn set_panel_geometry(&mut self, panel_id: u8, height_weight: f32, width_scale: f32, _offset_x: f32, _offset_y: f32) {
        self.set_panel_size_clamped(panel_id, width_scale, height_weight);
    }

    /// Sets free-floating X/Y offset (dp) in FREE mode (`snap_enabled == 0`), matching Kotlin.
    pub fn set_panel_free_offset(&mut self, panel_id: u8, offset_x: f32, offset_y: f32) {
        let count = (self.panel_count as usize).min(MAX_LAYOUT_PANELS);
        for i in 0..count {
            if self.panels[i].id == panel_id {
                if self.snap_enabled != 0 {
                    self.panels[i].offset_x = 0.0;
                    self.panels[i].offset_y = 0.0;
                } else {
                    self.panels[i].offset_x = offset_x.clamp(-260.0, 260.0);
                    self.panels[i].offset_y = offset_y.clamp(-320.0, 320.0);
                }
                self.active_preset_id = 4; // Custom
                return;
            }
        }
    }

    /// Zero-alloc magnetic resize matching Kotlin `setModularPanelSize` (5% snap, preserves free offsets when FREE).
    pub fn set_panel_size_clamped(&mut self, panel_id: u8, width_scale: f32, height_weight: f32) {
        let count = (self.panel_count as usize).min(MAX_LAYOUT_PANELS);
        for i in 0..count {
            if self.panels[i].id == panel_id {
                let mut w = width_scale.clamp(0.55, 1.00);
                let mut h = height_weight.clamp(0.50, 1.80);
                if self.snap_enabled != 0 {
                    w = ((w * 20.0).round() / 20.0).clamp(0.55, 1.00);
                    h = ((h * 20.0).round() / 20.0).clamp(0.50, 1.80);
                    self.panels[i].offset_x = 0.0;
                    self.panels[i].offset_y = 0.0;
                }
                self.panels[i].width_scale = w;
                self.panels[i].height_weight = h;
                self.active_preset_id = 4; // Custom
                return;
            }
        }
    }

    pub fn swap_panel_orders(&mut self, panel_a: u8, panel_b: u8) {
        let count = (self.panel_count as usize).min(MAX_LAYOUT_PANELS);
        let mut idx_a: Option<usize> = None;
        let mut idx_b: Option<usize> = None;
        for i in 0..count {
            if self.panels[i].id == panel_a { idx_a = Some(i); }
            if self.panels[i].id == panel_b { idx_b = Some(i); }
        }
        if let (Some(a), Some(b)) = (idx_a, idx_b) {
            let tmp = self.panels[a].order;
            self.panels[a].order = self.panels[b].order;
            self.panels[b].order = tmp;
            self.active_preset_id = 4;
        }
    }

    pub fn toggle_panel_order(&mut self) {
        self.swap_panel_orders(ModularPanelId::Editor as u8, ModularPanelId::Pads as u8);
    }

    pub fn apply_preset(&mut self, preset_id: u8) {
        self.active_preset_id = preset_id.min(3);
        let def = Self::default();
        self.panels = def.panels;
        match self.active_preset_id {
            1 => {
                // LIVE PADS
                self.panels[0].order = 1;
                self.panels[0].height_weight = 0.85;
                self.panels[1].order = 0;
                self.panels[1].height_weight = 1.25;
            }
            2 => {
                // PRO EDITOR+
                self.panels[0].order = 0;
                self.panels[0].height_weight = 1.25;
                self.panels[1].order = 1;
                self.panels[1].height_weight = 0.90;
            }
            3 => {
                // COMPACT
                self.panels[0].height_weight = 0.90;
                self.panels[1].height_weight = 0.95;
                self.panels[5].height_weight = 0.90;
                self.panels[8].height_weight = 0.90;
            }
            _ => {}
        }
    }

    pub fn reset_workspace(&mut self, workspace: u8) {
        let def = Self::default();
        let count = (self.panel_count as usize).min(MAX_LAYOUT_PANELS);
        for i in 0..count {
            if self.panels[i].workspace == workspace {
                self.panels[i] = def.panels[i];
            }
        }
        if workspace == WorkspaceLayoutId::Sample as u8 {
            self.pad_slot_order = def.pad_slot_order;
            self.pad_sizes = def.pad_sizes;
            self.sample_side_by_side = 0;
        } else if workspace == WorkspaceLayoutId::Sequence as u8 {
            self.seq_block_order = def.seq_block_order;
        }
    }

    pub fn set_pad_size(&mut self, pad_index: usize, scale: f32) {
        if pad_index < PAD_COUNT {
            self.pad_sizes[pad_index] = scale.clamp(MIN_PAD_SIZE_SCALE, MAX_PAD_SIZE_SCALE);
            self.active_preset_id = 4;
        }
    }

    /// Zero-alloc magnetic pad reorder within a 16-pad bank (no overlap).
    pub fn reorder_pad_in_bank(&mut self, bank: usize, src_pad_id: u8, target_slot: usize) {
        let base = (bank.min(3)) * 16;
        let dst = target_slot.min(15);
        let mut src_pos: Option<usize> = None;
        for i in 0..16 {
            if self.pad_slot_order[base + i] == src_pad_id {
                src_pos = Some(i);
                break;
            }
        }
        let Some(from) = src_pos else { return; };
        if from == dst { return; }
        let moving = self.pad_slot_order[base + from];
        if from < dst {
            for i in from..dst {
                self.pad_slot_order[base + i] = self.pad_slot_order[base + i + 1];
            }
        } else {
            for i in (dst + 1..=from).rev() {
                self.pad_slot_order[base + i] = self.pad_slot_order[base + i - 1];
            }
        }
        self.pad_slot_order[base + dst] = moving;
        self.active_preset_id = 4;
    }

    /// Zero-alloc magnetic tab bar reorder.
    pub fn reorder_tab(&mut self, tab_id: u8, target_idx: usize) {
        let dst = target_idx.min(TAB_COUNT - 1);
        let mut src_pos: Option<usize> = None;
        for i in 0..TAB_COUNT {
            if self.tab_order[i] == tab_id {
                src_pos = Some(i);
                break;
            }
        }
        let Some(from) = src_pos else { return; };
        if from == dst { return; }
        let moving = self.tab_order[from];
        if from < dst {
            for i in from..dst {
                self.tab_order[i] = self.tab_order[i + 1];
            }
        } else {
            for i in (dst + 1..=from).rev() {
                self.tab_order[i] = self.tab_order[i - 1];
            }
        }
        self.tab_order[dst] = moving;
        self.active_preset_id = 4;
    }

    /// Zero-alloc magnetic sequencer block reorder.
    pub fn reorder_seq_block(&mut self, block_id: u8, target_idx: usize) {
        let dst = target_idx.min(SEQ_BLOCK_COUNT - 1);
        let mut src_pos: Option<usize> = None;
        for i in 0..SEQ_BLOCK_COUNT {
            if self.seq_block_order[i] == block_id {
                src_pos = Some(i);
                break;
            }
        }
        let Some(from) = src_pos else { return; };
        if from == dst { return; }
        let moving = self.seq_block_order[from];
        if from < dst {
            for i in from..dst {
                self.seq_block_order[i] = self.seq_block_order[i + 1];
            }
        } else {
            for i in (dst + 1..=from).rev() {
                self.seq_block_order[i] = self.seq_block_order[i - 1];
            }
        }
        self.seq_block_order[dst] = moving;
        self.active_preset_id = 4;
    }

    /// Zero-alloc magnetic transport TopBar item reorder matching Kotlin `reorderTopBarItem`.
    pub fn reorder_top_bar_item(&mut self, item_id: u8, target_idx: usize) {
        let dst = target_idx.min(TOP_BAR_ITEM_COUNT - 1);
        let mut src_pos: Option<usize> = None;
        for i in 0..TOP_BAR_ITEM_COUNT {
            if self.top_bar_order[i] == item_id {
                src_pos = Some(i);
                break;
            }
        }
        let Some(from) = src_pos else { return; };
        if from == dst { return; }
        let moving = self.top_bar_order[from];
        if from < dst {
            for i in from..dst {
                self.top_bar_order[i] = self.top_bar_order[i + 1];
            }
        } else {
            for i in (dst + 1..=from).rev() {
                self.top_bar_order[i] = self.top_bar_order[i - 1];
            }
        }
        self.top_bar_order[dst] = moving;
        self.active_preset_id = 4;
    }

    /// Docks the transport TopBar at the top (`false`) or bottom (`true`).
    pub fn set_top_bar_on_bottom(&mut self, on_bottom: bool) {
        self.top_bar_on_bottom = if on_bottom { 1 } else { 0 };
        self.top_bar_floating = 0;
        self.top_bar_pos_x_frac = 0.0;
        self.top_bar_pos_y_frac = if on_bottom { 1.0 } else { 0.0 };
        self.top_bar_width_frac = 1.0;
        self.top_bar_scale = 1.0;
        self.active_preset_id = 4;
    }

    /// Zero-alloc drop-zone resolver matching Kotlin `resolveTopBarDropZone` (0=TOP, 1=BOTTOM, 2=FLOATING).
    pub fn resolve_top_bar_drop_zone(&self, x_frac: f32, y_frac: f32, width_frac: f32, scale: f32, docking_from_bar: bool) -> u8 {
        let snap = self.snap_enabled != 0;
        let edge = if snap { 0.16 } else { 0.08 };
        let y = y_frac.clamp(0.0, 1.0);
        let wide_enough = docking_from_bar || width_frac >= 0.70 || (snap && scale >= 0.85 && (0.0..=0.30).contains(&x_frac));
        if wide_enough && y <= edge {
            0
        } else if wide_enough && y >= 1.0 - edge {
            1
        } else {
            2
        }
    }

    /// Zero-alloc 2D magnetic drop for SAMPLE workspace (`EDITOR` / `PADS`), matching Kotlin `applySampleModuleDrop`.
    pub fn apply_sample_module_drop(&mut self, dragged_panel: u8, dx_px: f32, dy_px: f32, threshold_px: f32) {
        let ed = ModularPanelId::Editor as u8;
        let pd = ModularPanelId::Pads as u8;
        if dragged_panel != ed && dragged_panel != pd { return; }
        let other = if dragged_panel == ed { pd } else { ed };
        let ax = dx_px.abs();
        let ay = dy_px.abs();
        if ax.max(ay) < threshold_px { return; }
        let horizontal = ax > ay * 1.05;
        let put_first = if horizontal { dx_px < 0.0 } else { dy_px < 0.0 };
        let count = (self.panel_count as usize).min(MAX_LAYOUT_PANELS);
        for i in 0..count {
            if self.panels[i].id == dragged_panel {
                self.panels[i].order = if put_first { 0 } else { 1 };
                self.panels[i].offset_x = 0.0;
                self.panels[i].offset_y = 0.0;
            } else if self.panels[i].id == other {
                self.panels[i].order = if put_first { 1 } else { 0 };
                self.panels[i].offset_x = 0.0;
                self.panels[i].offset_y = 0.0;
            }
        }
        self.sample_side_by_side = if horizontal { 1 } else { 0 };
        self.active_preset_id = 4;
    }

    /// Zero-alloc free-floating 2D TopBar placement matching Kotlin `setTopBarFreePlacement`.
    pub fn set_top_bar_free_placement(
        &mut self,
        floating: bool,
        x_frac: f32,
        y_frac: f32,
        width_frac: f32,
        scale: f32,
    ) {
        let snap_edge = |v: f32, snap: bool| -> f32 {
            let c = v.clamp(0.0, 1.0);
            if !snap { return c; }
            if c < 0.08 { 0.0 }
            else if c > 0.92 { 1.0 }
            else if (c - 0.5).abs() < 0.06 { 0.5 }
            else { c }
        };
        let snap = self.snap_enabled != 0;
        let mut w = width_frac.clamp(0.30, 1.00);
        let mut s = scale.clamp(0.55, 1.25);
        if snap {
            w = ((w * 20.0).round() / 20.0).clamp(0.30, 1.00);
            s = ((s * 20.0).round() / 20.0).clamp(0.55, 1.25);
        }
        self.top_bar_floating = if floating { 1 } else { 0 };
        self.top_bar_pos_x_frac = snap_edge(x_frac, snap);
        self.top_bar_pos_y_frac = snap_edge(y_frac, snap);
        self.top_bar_width_frac = w;
        self.top_bar_scale = s;
        self.active_preset_id = 4;
    }

    /// Resets the transport TopBar to full-width docked at the top with default item order.
    pub fn reset_top_bar_layout(&mut self) {
        self.top_bar_order = [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10];
        self.top_bar_on_bottom = 0;
        self.top_bar_floating = 0;
        self.top_bar_pos_x_frac = 0.0;
        self.top_bar_pos_y_frac = 0.0;
        self.top_bar_width_frac = 1.0;
        self.top_bar_scale = 1.0;
        self.active_preset_id = 4;
    }
}
