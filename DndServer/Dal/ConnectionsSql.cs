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
                //Console.WriteLine("Error: " + e.Message);
            }
        }
        public void SQLCloseConnection(SqlConnection conn)
        {
            conn.Close();
        }
    }
}
