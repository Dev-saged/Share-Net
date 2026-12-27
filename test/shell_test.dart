import 'package:app/app.dart';
import 'package:app/config/app_theme.dart';
import 'package:app/engine/share_state.dart';
import 'package:app/ui/icons/app_icons.dart';
import 'package:app/ui/shell/app_shell.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Future<void> _tall(WidgetTester t) async {
  t.view.physicalSize = const Size(430, 1500);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
}

void main() {
  testWidgets('app builds RTL with home content', (tester) async {
    await _tall(tester);
    await tester.pumpWidget(const App());
    await tester.pump(const Duration(seconds: 1));
    final dir = Directionality.of(tester.element(find.byType(AppShell)));
    expect(dir, TextDirection.rtl);
    expect(find.text('اسم الشبكة'), findsOneWidget);
    expect(find.text('إيقاف المشاركة'), findsOneWidget);
  });

  testWidgets('devices tab shows a connected device', (tester) async {
    await _tall(tester);
    await tester.pumpWidget(const App());
    await tester.pump(const Duration(seconds: 1));
    await tester.tap(find.text('الأجهزة').last);
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('جوال آية'), findsWidgets);
  });

  testWidgets('settings tab shows save button', (tester) async {
    await _tall(tester);
    await tester.pumpWidget(const App());
    await tester.pump(const Duration(seconds: 1));
    await tester.tap(find.text('الإعدادات').last);
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('حفظ الإعدادات'), findsOneWidget);
  });

  testWidgets('toggle share stops sharing', (tester) async {
    await _tall(tester);
    final controller = ShareController();
    await tester.pumpWidget(MaterialApp(
      locale: const Locale('ar'),
      supportedLocales: const [Locale('ar')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      theme: AppTheme.build(Brightness.light),
      home: AppShell(controller: controller),
    ));
    await tester.pump(const Duration(seconds: 1));
    expect(controller.state.run, RunState.running);
    await tester.tap(find.text('إيقاف المشاركة'));
    await tester.pump();
    expect(controller.state.run, RunState.stopped);
  });

  testWidgets('with animations disabled content appears without delay', (tester) async {
    await _tall(tester);
    await tester.pumpWidget(const MediaQuery(
      data: MediaQueryData(disableAnimations: true),
      child: App(),
    ));
    await tester.pump();
    expect(find.text('إيقاف المشاركة'), findsOneWidget);
  });

  testWidgets('directional icons mirror in RTL only', (tester) async {
    Future<bool> mirrored(TextDirection d) async {
      await tester.pumpWidget(Directionality(textDirection: d, child: const AppIcon(AppIconData.back)));
      return find.byType(Transform).evaluate().any((e) {
        final t = e.widget as Transform;
        return t.transform.storage[0] < 0;
      });
    }

    expect(await mirrored(TextDirection.rtl), isTrue);
    expect(await mirrored(TextDirection.ltr), isFalse);
  });
}
