package idempiere.quicksift;

import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.compiere.model.MMessage;
import org.compiere.model.MToolBarButton;
import org.compiere.util.DB;
import org.compiere.util.Env;

/** Creates the Quick Find window toolbar button and its tooltip message (once). */
public final class AutoSetup {

	private static final Logger log = Logger.getLogger(AutoSetup.class.getName());
	public static final String ACTION = QuickFindAction.class.getName();
	private static final String OLD_ACTION = "id.idempiere.customtheme.QuickFindAction";
	private static volatile boolean done = false;

	private AutoSetup() {}

	public static synchronized void run() {
		if (done) return;
		try {
			if (!DB.isConnected()) return;
			Properties ctx = Env.getCtx();
			if (ctx == null) ctx = new Properties();
			Env.setContext(ctx, "#AD_Client_ID", 0);
			Env.setContext(ctx, "#AD_Org_ID", 0);
			Env.setContext(ctx, "#AD_User_ID", 100);
			Env.setContext(ctx, "#AD_Language", "en_US");

			String sql = "SELECT AD_ToolBarButton_ID FROM AD_ToolBarButton WHERE ActionClassName=? AND AD_Client_ID=0";
			int btnId = DB.getSQLValue(null, sql, ACTION);
			if (btnId <= 0) {
				// take over the button of the earlier Theme Pack plugin (keeps its active flag and role settings)
				int oldId = DB.getSQLValue(null, sql, OLD_ACTION);
				if (oldId > 0) {
					MToolBarButton b = new MToolBarButton(ctx, oldId, null);
					b.setActionClassName(ACTION);
					b.saveEx();
					log.info("Toolbar button " + oldId + " moved to " + ACTION);
				} else {
					MToolBarButton b = new MToolBarButton(ctx, 0, null);
					b.setName("QuickFind");
					b.setComponentName("QuickFind");
					b.setAction("W");
					b.setActionClassName(ACTION);
					b.setIsCustomization(true);
					b.setIsAddSeparator(true);
					b.setIsShowMore(false);
					b.setSeqNo(1000);
					b.setEntityType("U");
					b.saveEx();
					log.info("Toolbar button 'QuickFind' created, AD_ToolBarButton_ID=" + b.get_ID());
				}
			}
			String key = ACTION + ".label";
			if (DB.getSQLValue(null, "SELECT AD_Message_ID FROM AD_Message WHERE Value=?", key) <= 0) {
				MMessage m = new MMessage(ctx, 0, null);
				m.setValue(key);
				m.setMsgText("Quick Find");
				m.setMsgTip("Quick Find: filter this tab");
				m.setMsgType("I");
				m.setEntityType("U");
				m.saveEx();
			}
			done = true;
		} catch (Throwable t) {
			log.log(Level.WARNING, "Could not create the QuickSift toolbar button", t);
		}
	}
}
