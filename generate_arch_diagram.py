import matplotlib.pyplot as plt
import matplotlib.patches as patches

# Set up figure with clean aspect ratio
fig, ax = plt.subplots(figsize=(12, 6.8), dpi=300)
ax.set_xlim(0, 12)
ax.set_ylim(0.4, 7.2)
ax.axis('off')

# Color palette (TDT Bank Sovereign Theme)
COLOR_PRIMARY = '#7B0049'
COLOR_SECONDARY = '#A50064'
COLOR_BG_CARD = '#F9F9FB'
COLOR_HIGHLIGHT = '#FCE4F1'
COLOR_TEXT = '#1A1C1D'
COLOR_BORDER = '#8A7079'
COLOR_BLUE = '#1565C0'
COLOR_ORANGE = '#E65100'

# 1. CLIENT TIER (Android App)
box_client = patches.FancyBboxPatch((0.5, 0.6), 3.4, 6.3, boxstyle="round,pad=0.15",
                                   ec=COLOR_PRIMARY, fc='#FFF0F5', lw=2)
ax.add_patch(box_client)
ax.text(2.2, 6.55, 'CLIENT TIER (Android App)\nJava & XML / MVVM',
        ha='center', va='center', fontsize=11, fontweight='bold', color=COLOR_PRIMARY)

# Client Inner Layers (Card heights: 0.8, gaps: 0.6)
card_y = [5.4, 4.0, 2.6, 1.2]
card_labels = [
    'UI View Layer\n(Activities & Fragments)',
    'ViewModel & LiveData\n(UI State Management)',
    'Repository Pattern\n(CustomerRepository)',
    'Local Data Cache\n(Memory / SharedPreferences)'
]
card_bgs = ['#FFFFFF', '#FFFFFF', COLOR_HIGHLIGHT, '#FFFFFF']

for i, (label, y, bg) in enumerate(zip(card_labels, card_y, card_bgs)):
    card = patches.FancyBboxPatch((0.8, y-0.4), 2.8, 0.8, boxstyle="round,pad=0.08",
                                  ec=COLOR_BORDER, fc=bg, lw=1.2)
    ax.add_patch(card)
    ax.text(2.2, y, label, ha='center', va='center', fontsize=9.5, fontweight='bold', color=COLOR_PRIMARY)

# Vertical Downward Arrows (Cleanly placed in the gaps between cards)
# Gap 1: between y=5.0 and y=4.4 -> Arrow from 4.92 to 4.48
ax.annotate('', xy=(2.2, 4.48), xytext=(2.2, 4.92),
            arrowprops=dict(arrowstyle="-|>", color=COLOR_PRIMARY, lw=1.8, mutation_scale=12))

# Gap 2: between y=3.6 and y=3.0 -> Arrow from 3.52 to 3.08
ax.annotate('', xy=(2.2, 3.08), xytext=(2.2, 3.52),
            arrowprops=dict(arrowstyle="-|>", color=COLOR_PRIMARY, lw=1.8, mutation_scale=12))

# Gap 3: between y=2.2 and y=1.6 -> Arrow from 2.12 to 1.68
ax.annotate('', xy=(2.2, 1.68), xytext=(2.2, 2.12),
            arrowprops=dict(arrowstyle="-|>", color=COLOR_PRIMARY, lw=1.8, mutation_scale=12))


# 2. CLOUD BACKEND TIER (Firebase Cloud)
box_cloud = patches.FancyBboxPatch((4.3, 0.6), 3.4, 6.3, boxstyle="round,pad=0.15",
                                  ec='#F57C00', fc='#FFF8E1', lw=2)
ax.add_patch(box_cloud)
ax.text(6.0, 6.55, 'BACKEND TIER (Google Firebase)\nCloud Services',
        ha='center', va='center', fontsize=11, fontweight='bold', color=COLOR_ORANGE)

cloud_components = [
    ('Firebase Authentication\n(Xác thực & Phân quyền User)', 5.2),
    ('Cloud Firestore (NoSQL DB)\n(Users, Accounts, Transactions)', 3.5),
    ('Firebase Storage\n(Lưu trữ ảnh eKYC Sinh trắc)', 1.8)
]

for label, y in cloud_components:
    card = patches.FancyBboxPatch((4.6, y-0.45), 2.8, 0.9, boxstyle="round,pad=0.08",
                                  ec='#FFB74D', fc='#FFFFFF', lw=1.2)
    ax.add_patch(card)
    ax.text(6.0, y, label, ha='center', va='center', fontsize=9.5, fontweight='bold', color=COLOR_ORANGE)


# 3. EXTERNAL SERVICES TIER
box_ext = patches.FancyBboxPatch((8.1, 0.6), 3.4, 6.3, boxstyle="round,pad=0.15",
                                 ec='#1E88E5', fc='#E3F2FD', lw=2)
ax.add_patch(box_ext)
ax.text(9.8, 6.55, 'EXTERNAL SERVICES TIER\nThird-Party APIs',
        ha='center', va='center', fontsize=11, fontweight='bold', color=COLOR_BLUE)

ext_components = [
    ('Google Maps SDK & Directions API\n(Định vị GPS & Chỉ đường ATM)', 5.2),
    ('Stripe SDK & VNPay Sandbox\n(Cổng thanh toán Nạp/Rút)', 3.5),
    ('Google Gemini LLM REST API\n(AI Chatbot thông minh)', 1.8)
]

for label, y in ext_components:
    card = patches.FancyBboxPatch((8.4, y-0.45), 2.8, 0.9, boxstyle="round,pad=0.08",
                                  ec='#90CAF9', fc='#FFFFFF', lw=1.2)
    ax.add_patch(card)
    ax.text(9.8, y, label, ha='center', va='center', fontsize=9.5, fontweight='bold', color=COLOR_BLUE)


# HORIZONTAL CONNECTIONS (Neat, non-overlapping double-headed arrows)

# Connection 1: Repository (x=3.6, y=2.6) <---> Firestore (x=4.6, y=3.5) or Client <---> Backend
# Place arrow at y = 2.6 connecting Client (x=3.6) to Backend (x=4.6)
ax.annotate('', xy=(4.52, 2.6), xytext=(3.68, 2.6),
            arrowprops=dict(arrowstyle="<->", color=COLOR_PRIMARY, lw=2, mutation_scale=12))

# Label above arrow with white background box to prevent any text collision
ax.text(4.1, 3.0, 'HTTPS / SDK', ha='center', va='center', fontsize=8.5, fontweight='bold',
        color=COLOR_PRIMARY, bbox=dict(boxstyle="round,pad=0.2", fc='#FFFFFF', ec=COLOR_PRIMARY, lw=1))

# Connection 2: Backend <---> External Services (y = 3.5)
# Connecting Firestore (x=7.4, y=3.5) to External Services (x=8.4, y=3.5)
ax.annotate('', xy=(8.32, 3.5), xytext=(7.48, 3.5),
            arrowprops=dict(arrowstyle="<->", color=COLOR_BLUE, lw=2, mutation_scale=12))

# Label above Connection 2 with white background box
ax.text(7.9, 3.9, 'REST API', ha='center', va='center', fontsize=8.5, fontweight='bold',
        color=COLOR_BLUE, bbox=dict(boxstyle="round,pad=0.2", fc='#FFFFFF', ec=COLOR_BLUE, lw=1))


plt.tight_layout()
output_img_path = r'D:\TH_UDDD\ARCHITECTURE.png'
plt.savefig(output_img_path, bbox_inches='tight')
print('NEAT_ARROWS_ARCHITECTURE_DIAGRAM_GENERATED_SUCCESSFULLY')
