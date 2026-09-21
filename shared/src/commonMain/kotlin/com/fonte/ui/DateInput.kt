package com.fonte.ui

import com.fonte.i18n.S
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.fonte.data.formatFr
import com.fonte.data.parseFrDate
import kotlinx.datetime.LocalDate

/**
 * Champ de date JJ/MM/AAAA. L'état ne contient que les chiffres ; les barres sont
 * dessinées par une transformation visuelle, qui sait où placer le curseur. Réécrire
 * le texte formaté à chaque frappe, comme avant, renvoyait le curseur en fin ou au
 * mauvais endroit dès qu'on corrigeait au milieu.
 */
@Composable
fun DateInput(
    digits: String,
    onDigits: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = S.t("jj_mm_aaaa"),
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    imeAction: ImeAction = ImeAction.Next
) {
    OutlinedTextField(
        value = digits,
        onValueChange = { raw -> onDigits(raw.filter { it.isDigit() }.take(8)) },
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        supportingText = supportingText,
        isError = isError,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = DateMask,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        modifier = modifier
    )
}

/**
 * « 14051996 » → date, ou null tant que les huit chiffres ne font pas une date
 * plausible : entre 1900 et cent ans après aujourd'hui, pour qu'une frappe au
 * milieu du champ ne fabrique pas un âge de −3 000 ans.
 */
fun dateFromDigits(digits: String): LocalDate? {
    if (digits.length != 8) return null
    val year = digits.substring(4).toIntOrNull() ?: return null
    if (year < 1900 || year > com.fonte.data.today().year + 100) return null
    return parseFrDate("${digits.substring(0, 2)}/${digits.substring(2, 4)}/${digits.substring(4)}")
}

fun LocalDate.toDigits(): String = formatFr("ddMMyyyy")

private object DateMask : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val d = text.text
        val out = buildString {
            d.forEachIndexed { i, c ->
                if (i == 2 || i == 4) append('/')
                append(c)
            }
        }
        val mapping = object : OffsetMapping {
            // Chaque chiffre après le 2e et le 4e est décalé d'une barre.
            override fun originalToTransformed(offset: Int): Int = offset + (if (offset > 2) 1 else 0) + (if (offset > 4) 1 else 0)
            override fun transformedToOriginal(offset: Int): Int = offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)
        }
        return TransformedText(AnnotatedString(out), mapping)
    }
}
