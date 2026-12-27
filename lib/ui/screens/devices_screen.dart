import 'package:material_ui/material_ui.dart';

import '../../config/app_theme.dart';
import '../../engine/share_state.dart';
import '../icons/app_icons.dart';
import '../motion/motion.dart';
import '../motion/staggered.dart';
import '../widgets/bits.dart';

class DevicesScreen extends StatelessWidget {
  const DevicesScreen({super.key, required this.controller});
  final ShareController controller;

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: controller,
      builder: (context, _) {
        final s = controller.state;
        final b = context.brand;
        if (s.devices.isEmpty) {
          return Center(child: Text('لا يوجد جهاز متصل بعد', style: TextStyle(color: b.mute)));
        }
        return ListView(
          padding: const EdgeInsets.fromLTRB(16, 14, 16, 28),
          children: [
            for (var i = 0; i < s.devices.length; i++)
              StaggeredEntrance(index: i, child: _DeviceCard(device: s.devices[i], controller: controller)),
          ],
        );
      },
    );
  }
}

class _DeviceCard extends StatelessWidget {
  const _DeviceCard({required this.device, required this.controller});
  final ConnectedDevice device;
  final ShareController controller;

  @override
  Widget build(BuildContext context) {
    final b = context.brand;
    final blocked = device.blocked;
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: b.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: blocked ? b.danger.withValues(alpha: 0.5) : b.line),
      ),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Container(
            width: 9,
            height: 9,
            decoration: BoxDecoration(color: blocked ? b.danger : const Color(0xFF6FD34A), shape: BoxShape.circle),
          ),
          const SizedBox(width: 10),
          Expanded(child: Text(device.name, style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: b.ink))),
          Ltr(device.ip, style: TextStyle(fontSize: 11, color: b.mute)),
        ]),
        const SizedBox(height: 10),
        Row(children: [
          _stat(b, 'الاستهلاك', formatBytes(device.usedBytes)),
          const SizedBox(width: 10),
          _stat(b, 'الحد', device.limitKbps > 0 ? '${device.limitKbps} ك.ب/ث' : 'بلا حد'),
        ]),
        const SizedBox(height: 12),
        Row(children: [
          Expanded(
            child: _btn(
              context,
              label: blocked ? 'سماح' : 'طرد',
              danger: !blocked,
              onTap: () {
                Haptics.tick(context);
                controller.kick(device.ip, !blocked);
              },
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: _btn(
              context,
              label: device.limitKbps > 0 ? 'إلغاء الحد' : 'تحديد سرعة',
              danger: false,
              onTap: () {
                Haptics.tick(context);
                controller.setLimit(device.ip, device.limitKbps > 0 ? 0 : 512);
              },
            ),
          ),
        ]),
      ]),
    );
  }

  Widget _stat(BrandColors b, String label, String value) => Expanded(
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
          decoration: BoxDecoration(color: b.line.withValues(alpha: 0.35), borderRadius: BorderRadius.circular(12)),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(label, style: TextStyle(fontSize: 11, color: b.mute)),
            const SizedBox(height: 1),
            Ltr(value, style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: b.ink)),
          ]),
        ),
      );

  Widget _btn(BuildContext context, {required String label, required bool danger, required VoidCallback onTap}) {
    final b = context.brand;
    final color = danger ? b.danger : b.accent;
    return InkWell(
      borderRadius: BorderRadius.circular(12),
      onTap: onTap,
      child: Container(
        height: 42,
        alignment: Alignment.center,
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: color.withValues(alpha: 0.4)),
        ),
        child: Row(mainAxisSize: MainAxisSize.min, children: [
          AppIcon(danger ? AppIconData.close : AppIconData.check, size: 18, color: color),
          const SizedBox(width: 6),
          Flexible(child: Text(label, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700, color: color))),
        ]),
      ),
    );
  }
}
