import 'package:material_ui/material_ui.dart';

import '../../engine/share_state.dart';
import '../../update/update_banner.dart';
import '../icons/app_icons.dart';
import '../motion/motion.dart';
import '../screens/devices_screen.dart';
import '../screens/home_screen.dart';
import '../screens/settings_screen.dart';

/// هيكل التنقل: ثلاث وجهات (الرئيسية/الأجهزة/الإعدادات). تلاشٍ قصير عند التبديل + اهتزاز خفيف.
class AppShell extends StatefulWidget {
  const AppShell({super.key, this.controller});

  final ShareController? controller;

  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  late final ShareController _controller = widget.controller ?? ShareController();
  int _index = 0;

  @override
  void dispose() {
    if (widget.controller == null) _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final titles = ['الرئيسية', 'الأجهزة', 'الإعدادات'];
    final pages = <Widget>[
      HomeScreen(key: const ValueKey('home'), controller: _controller),
      DevicesScreen(key: const ValueKey('devices'), controller: _controller),
      SettingsScreen(key: const ValueKey('settings'), controller: _controller),
    ];
    return Scaffold(
      appBar: AppBar(title: Text(titles[_index]), centerTitle: false),
      body: Column(
        children: [
          const UpdateBanner(),
          Expanded(
            child: AnimatedSwitcher(
              duration: context.motionEnabled ? MotionSpecs.swap : Duration.zero,
              child: pages[_index],
            ),
          ),
        ],
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _index,
        onDestinationSelected: (i) {
          Haptics.tick(context);
          setState(() => _index = i);
        },
        destinations: const [
          NavigationDestination(icon: AppIcon(AppIconData.home), label: 'الرئيسية'),
          NavigationDestination(icon: AppIcon(AppIconData.devices), label: 'الأجهزة'),
          NavigationDestination(icon: AppIcon(AppIconData.settings), label: 'الإعدادات'),
        ],
      ),
    );
  }
}
