@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.material3

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.vector.ImageVector

class ColorScheme(
    val primary: Color, val onPrimary: Color, val primaryContainer: Color, val onPrimaryContainer: Color,
    val secondary: Color, val onSecondary: Color, val secondaryContainer: Color, val onSecondaryContainer: Color,
    val tertiary: Color, val onTertiary: Color, val background: Color, val onBackground: Color,
    val surface: Color, val onSurface: Color, val surfaceVariant: Color, val onSurfaceVariant: Color,
    val outline: Color, val outlineVariant: Color, val error: Color, val onError: Color
)
fun darkColorScheme(
    primary: Color = Color(0), onPrimary: Color = Color(0), primaryContainer: Color = Color(0), onPrimaryContainer: Color = Color(0),
    secondary: Color = Color(0), onSecondary: Color = Color(0), secondaryContainer: Color = Color(0), onSecondaryContainer: Color = Color(0),
    tertiary: Color = Color(0), onTertiary: Color = Color(0), background: Color = Color(0), onBackground: Color = Color(0),
    surface: Color = Color(0), onSurface: Color = Color(0), surfaceVariant: Color = Color(0), onSurfaceVariant: Color = Color(0),
    outline: Color = Color(0), outlineVariant: Color = Color(0), error: Color = Color(0), onError: Color = Color(0)
): ColorScheme = throw UnsupportedOperationException()
fun lightColorScheme(
    primary: Color = Color(0), onPrimary: Color = Color(0), primaryContainer: Color = Color(0), onPrimaryContainer: Color = Color(0),
    secondary: Color = Color(0), onSecondary: Color = Color(0), secondaryContainer: Color = Color(0), onSecondaryContainer: Color = Color(0),
    tertiary: Color = Color(0), onTertiary: Color = Color(0), background: Color = Color(0), onBackground: Color = Color(0),
    surface: Color = Color(0), onSurface: Color = Color(0), surfaceVariant: Color = Color(0), onSurfaceVariant: Color = Color(0),
    outline: Color = Color(0), outlineVariant: Color = Color(0), error: Color = Color(0), onError: Color = Color(0)
): ColorScheme = throw UnsupportedOperationException()

class Typography(
    val displayLarge: TextStyle = TextStyle(), val displayMedium: TextStyle = TextStyle(), val displaySmall: TextStyle = TextStyle(),
    val headlineLarge: TextStyle = TextStyle(), val headlineMedium: TextStyle = TextStyle(), val headlineSmall: TextStyle = TextStyle(),
    val titleLarge: TextStyle = TextStyle(), val titleMedium: TextStyle = TextStyle(), val titleSmall: TextStyle = TextStyle(),
    val bodyLarge: TextStyle = TextStyle(), val bodyMedium: TextStyle = TextStyle(), val bodySmall: TextStyle = TextStyle(),
    val labelLarge: TextStyle = TextStyle(), val labelMedium: TextStyle = TextStyle(), val labelSmall: TextStyle = TextStyle()
)
object MaterialTheme {
    val colorScheme: ColorScheme get() = throw UnsupportedOperationException()
    val typography: Typography get() = throw UnsupportedOperationException()
    val shapes: Any? get() = null
}
@Composable fun MaterialTheme(colorScheme: ColorScheme = MaterialTheme.colorScheme, typography: Typography = Typography(), content: () -> Unit) {}

enum class ButtonDefaults2
object ButtonDefaults {
    @Composable fun buttonColors(containerColor: Color = Color(0), contentColor: Color = Color(0)): Any? = null
    @Composable fun textButtonColors(containerColor: Color = Color(0), contentColor: Color = Color(0)): Any? = null
    val ButtonDefaults2: Any get() = Any()
}
object OutlinedTextFieldDefaults {
    @Composable fun colors(
        focusedTextColor: Color = Color(0), unfocusedTextColor: Color = Color(0), disabledTextColor: Color = Color(0),
        focusedContainerColor: Color = Color(0), unfocusedContainerColor: Color = Color(0), disabledContainerColor: Color = Color(0),
        focusedBorderColor: Color = Color(0), unfocusedBorderColor: Color = Color(0), disabledBorderColor: Color = Color(0),
        focusedLabelColor: Color = Color(0), unfocusedLabelColor: Color = Color(0), disabledLabelColor: Color = Color(0),
        disabledPlaceholderColor: Color = Color(0), cursorColor: Color = Color(0)
    ): Any? = null
}

@Composable fun Icon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = Color(0)) {}
@Composable fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null, colors: Any? = null, elevation: Any? = null, border: BorderStroke? = null, contentPadding: PaddingValues = PaddingValues.Zero, content: RowScope.() -> Unit) {}
@Composable fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null, border: BorderStroke? = null, colors: Any? = null, contentPadding: PaddingValues = PaddingValues.Zero, content: RowScope.() -> Unit) {}
@Composable fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null, colors: Any? = null, contentPadding: PaddingValues = PaddingValues.Zero, content: RowScope.() -> Unit) {}
@Composable fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: () -> Unit) {}
@Composable fun FloatingActionButton(onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape? = null, containerColor: Color = Color(0), contentColor: Color = Color(0), elevation: Any? = null, content: () -> Unit) {}
@Composable fun Card(modifier: Modifier = Modifier, shape: Shape? = null, colors: Any? = null, elevation: Any? = null, border: BorderStroke? = null, content: ColumnScope.() -> Unit) {}
@Composable fun OutlinedTextField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, readOnly: Boolean = false, textStyle: TextStyle = TextStyle(), label: (() -> Unit)? = null, placeholder: (() -> Unit)? = null, leadingIcon: (() -> Unit)? = null, trailingIcon: (() -> Unit)? = null, prefix: (() -> Unit)? = null, suffix: (() -> Unit)? = null, supportingText: (() -> Unit)? = null, isError: Boolean = false, visualTransformation: Any? = null, keyboardOptions: Any? = null, keyboardActions: Any? = null, singleLine: Boolean = false, maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, shape: Shape? = null, colors: Any? = null, interactionSource: Any? = null) {}
@Composable fun TextField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, readOnly: Boolean = false, textStyle: TextStyle = TextStyle(), label: (() -> Unit)? = null, placeholder: (() -> Unit)? = null, leadingIcon: (() -> Unit)? = null, trailingIcon: (() -> Unit)? = null, singleLine: Boolean = false, maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, shape: Shape? = null, colors: Any? = null) {}
@Composable fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true, colors: Any? = null) {}
@Composable fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true, colors: Any? = null) {}
@Composable fun RadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {}
@Composable fun Slider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0) {}
@Composable fun Divider(modifier: Modifier = Modifier, thickness: Dp = Dp(1f), color: Color = Color(0)) {}
@Composable fun HorizontalDivider(modifier: Modifier = Modifier, thickness: Dp = Dp(1f), color: Color = Color(0)) {}
@Composable fun VerticalDivider(modifier: Modifier = Modifier, thickness: Dp = Dp(1f), color: Color = Color(0)) {}
@Composable fun CircularProgressIndicator(modifier: Modifier = Modifier, color: Color = Color(0), strokeWidth: Dp = Dp(4f), trackColor: Color = Color(0), strokeCap: Any? = null) {}
@Composable fun LinearProgressIndicator(progress: () -> Float, modifier: Modifier = Modifier, color: Color = Color(0), trackColor: Color = Color(0), strokeCap: Any? = null) {}
@Composable fun Snackbar(modifier: Modifier = Modifier, action: (() -> Unit)? = null, content: () -> Unit) {}
@Composable fun Surface(modifier: Modifier = Modifier, shape: Shape? = null, color: Color = Color(0), contentColor: Color = Color(0), tonalElevation: Dp = Dp(0f), shadowElevation: Dp = Dp(0f), border: BorderStroke? = null, onClick: (() -> Unit)? = null, content: () -> Unit) {}
@Composable fun Scaffold(modifier: Modifier = Modifier, topBar: (() -> Unit)? = null, bottomBar: (() -> Unit)? = null, snackbarHost: (() -> Unit)? = null, floatingActionButton: (() -> Unit)? = null, floatingActionButtonPosition: Any? = null, containerColor: Color = Color(0), contentColor: Color = Color(0), contentWindowInsets: Any? = null, content: (PaddingValues) -> Unit) {}
@Composable fun AlertDialog(onDismissRequest: () -> Unit, confirmButton: () -> Unit, modifier: Modifier = Modifier, dismissButton: (() -> Unit)? = null, icon: (() -> Unit)? = null, title: (() -> Unit)? = null, text: (() -> Unit)? = null, shape: Shape? = null, containerColor: Color = Color(0), titleContentColor: Color = Color(0), textContentColor: Color = Color(0)) {}
@Composable fun Dialog(onDismissRequest: () -> Unit, properties: Any? = null, content: () -> Unit) {}
@Composable fun NavigationBar(modifier: Modifier = Modifier, containerColor: Color = Color(0), contentColor: Color = Color(0), tonalElevation: Dp = Dp(0f), windowInsets: Any? = null, content: () -> Unit) {}
@Composable fun NavigationBarItem(selected: Boolean, onClick: () -> Unit, icon: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: (() -> Unit)? = null, alwaysShowLabel: Boolean = true, colors: Any? = null, interactionSource: Any? = null) {}
@Composable fun TabRow(selectedTabIndex: Int, modifier: Modifier = Modifier, containerColor: Color = Color(0), contentColor: Color = Color(0), divider: () -> Unit = {}, tabs: () -> Unit) {}
@Composable fun Tab(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, text: (() -> Unit)? = null, icon: (() -> Unit)? = null) {}
class TabPosition
@Composable fun Badge(modifier: Modifier = Modifier, containerColor: Color = Color(0), contentColor: Color = Color(0), content: (() -> Unit)? = null) {}
@Composable fun BadgedBox(badge: () -> Unit, modifier: Modifier = Modifier, content: () -> Unit) {}

@Composable fun ListItem(headlineContent: () -> Unit, modifier: Modifier = Modifier, overlineContent: (() -> Unit)? = null, supportingContent: (() -> Unit)? = null, leadingContent: (() -> Unit)? = null, trailingContent: (() -> Unit)? = null) {}

@Composable fun Menu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: ColumnScope.() -> Unit) {}
@Composable fun DropdownMenuItem(text: () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, leadingIcon: (() -> Unit)? = null, trailingIcon: (() -> Unit)? = null, enabled: Boolean = true) {}
@Composable fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: ColumnScope.() -> Unit) {}

annotation class ExperimentalMaterial3Api
@Composable fun TopAppBar(title: () -> Unit, modifier: Modifier = Modifier, navigationIcon: (() -> Unit)? = null, actions: RowScope.() -> Unit = {}, colors: Any? = null, scrollBehavior: Any? = null) {}
@Composable fun CenterAlignedTopAppBar(title: () -> Unit, modifier: Modifier = Modifier, navigationIcon: (() -> Unit)? = null, actions: RowScope.() -> Unit = {}, colors: Any? = null) {}
object TopAppBarDefaults { @Composable fun topAppBarColors(containerColor: Color = Color(0), titleContentColor: Color = Color(0)): Any? = null }
@Composable fun ModalBottomSheet(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, sheetState: Any? = null, shape: Shape? = null, containerColor: Color = Color(0), contentColor: Color = Color(0), tonalElevation: Dp = Dp(0f), scrimColor: Color = Color(0), dragHandle: (() -> Unit)? = null, contentWindowInsets: Any? = null, properties: Any? = null, content: ColumnScope.() -> Unit) {}
class SheetState
@Composable fun rememberModalBottomSheetState(skipPartiallyExpanded: Boolean = false): SheetState = SheetState()
@Composable fun DatePicker(state: DatePickerState, modifier: Modifier = Modifier, dateFormatter: Any? = null, title: (() -> Unit)? = null, headline: (() -> Unit)? = null, showModeToggle: Boolean = true) {}
class DatePickerState { val selectedDateMillis: Long? get() = null }
@Composable fun rememberDatePickerState(initialSelectedDateMillis: Long? = null, initialDisplayedMonthMillis: Long? = null, yearRange: IntRange = 1900..2100, initialDisplayMode: Int = 0, selectableDates: Any? = null): DatePickerState = DatePickerState()
@Composable fun DatePickerDialog(onDismissRequest: () -> Unit, confirmButton: () -> Unit, modifier: Modifier = Modifier, dismissButton: (() -> Unit)? = null, shape: Shape? = null, tonalElevation: Dp = Dp(0f), colors: Any? = null, properties: Any? = null, content: ColumnScope.() -> Unit) {}
@Composable fun SegmentedButton(selected: Boolean, onClick: () -> Unit, shape: Shape? = null, modifier: Modifier = Modifier, enabled: Boolean = true, colors: Any? = null, border: BorderStroke? = null, content: () -> Unit) {}

/** One Text() with the full parameter list (style + typography overrides together, as in Compose). */
@Composable fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color(0),
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: Any? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: Any? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((Any) -> Unit)? = null,
    style: TextStyle = TextStyle()
) {}

/** Extended FAB (uses a text label next to the icon). */
@Composable fun ExtendedFloatingActionButton(onClick: () -> Unit, text: @Composable () -> Unit, icon: @Composable () -> Unit = {}) {}
@Composable fun ExtendedFloatingActionButton(text: @Composable () -> Unit, onClick: () -> Unit) {}
