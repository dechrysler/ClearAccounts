package es.upm.clearaccounts.util;

import android.content.Context;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.model.GroupType;
import es.upm.clearaccounts.data.model.PaymentMethod;
import es.upm.clearaccounts.data.model.SplitType;

/**
 * Traduce los enums que llegan del backend (en inglés y mayúsculas) a los textos de
 * strings.xml que ve el usuario.
 */
public final class Labels {

    /** Orden de los métodos de pago en los desplegables (igual que en strings.xml). */
    public static final PaymentMethod[] PAYMENT_METHODS = {
            PaymentMethod.CARD, PaymentMethod.CASH, PaymentMethod.BIZUM,
            PaymentMethod.TRANSFER, PaymentMethod.OTHER};

    /** Orden de los tipos de grupo en los desplegables. */
    public static final GroupType[] GROUP_TYPES = {
            GroupType.TRIP, GroupType.COUPLE, GroupType.HOME, GroupType.FRIENDS, GroupType.OTHER};

    private Labels() {
    }

    public static String paymentMethod(Context context, PaymentMethod method) {
        if (method == null) {
            return "";
        }
        switch (method) {
            case CASH:
                return context.getString(R.string.payment_cash);
            case CARD:
                return context.getString(R.string.payment_card);
            case BIZUM:
                return context.getString(R.string.payment_bizum);
            case TRANSFER:
                return context.getString(R.string.payment_transfer);
            default:
                return context.getString(R.string.payment_other);
        }
    }

    public static String groupType(Context context, GroupType type) {
        if (type == null) {
            return "";
        }
        switch (type) {
            case TRIP:
                return context.getString(R.string.group_type_trip);
            case COUPLE:
                return context.getString(R.string.group_type_couple);
            case HOME:
                return context.getString(R.string.group_type_home);
            case FRIENDS:
                return context.getString(R.string.group_type_friends);
            default:
                return context.getString(R.string.group_type_other);
        }
    }

    public static String splitType(Context context, SplitType type) {
        if (type == null) {
            return "";
        }
        switch (type) {
            case EXACT:
                return context.getString(R.string.split_exact);
            case PERCENT:
                return context.getString(R.string.split_percent);
            default:
                return context.getString(R.string.split_equal);
        }
    }
}
