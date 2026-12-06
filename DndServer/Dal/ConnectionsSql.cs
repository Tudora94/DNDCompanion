using System.Data.SqlClient;

namespace DndServer.Dal
{
    public class ConnectionsSql
    {
        public void SqlOpenConnection(SqlConnection conn)
        {
            conn.ConnectionString = DbSettings.ConnectionString;

            try
            {

                conn.Open();

            }
            catch (Exception e)
            {
                // Callers carry on and fail at their first command ("requires an open and available Connection"),
                // so this is the only place the real reason (login failed, instance not found, certificate) is
                // seen (#197).
                DbSettings.Log.LogError(e, "Couldn't open a SQL connection to {DataSource}", DbSettings.DataSource);
            }
        }
        public void SQLCloseConnection(SqlConnection conn)
        {
            conn.Close();
        }
    }
}
